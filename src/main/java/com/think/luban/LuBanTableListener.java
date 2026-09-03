package com.think.luban;

import com.think.luban.manager.TableManager;
import com.think.luban.repository.CfgRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.filefilter.FileFilterUtils;
import org.apache.commons.io.monitor.FileAlterationListenerAdaptor;
import org.apache.commons.io.monitor.FileAlterationMonitor;
import org.apache.commons.io.monitor.FileAlterationObserver;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.io.File;
import java.io.Serializable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
@RequiredArgsConstructor
public class LuBanTableListener implements SmartInitializingSingleton {
    private final LuBanTableProperties properties;
    private final TableManager tableManager;
    private final ApplicationContext applicationContext;
    private final ResourceLoader resourceLoader;
    private FileAlterationObserver fileAlterationObserver;
    private FileAlterationMonitor fileAlterationMonitor;
    private final Map<String, Long> lastLoadTime = new ConcurrentHashMap<>();
    private final ScheduledExecutorService retryScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "luban-retry-scheduler");
        t.setDaemon(true);
        return t;
    });
    /** 防抖时间，同一文件在此间隔内不重复加载 */
    private static final long DEBOUNCE_TIME = 1000;
    /** 文件写入稳定时间，文件最后修改距今超过此值才认为写入完成 */
    private static final long FILE_STABLE_TIME = 2000;
    /** 文件未稳定时的延迟重试时间 */
    private static final long RETRY_DELAY = 3000;
    private volatile boolean monitorStarted = false;

    /**
     * 所有单例 Bean 初始化完成后调用。
     * <p>
     * 先主动触发所有 TableRepositoryFactoryBean 初始化（确保 Handler 注册到 tableMap），
     * 再调用 {@link TableManager#ensureAllLoaded()} 确保所有表数据已加载。
     * 不依赖 Spring 对 SmartInitializingSingleton 的回调顺序。
     */
    @Override
    public void afterSingletonsInstantiated() {
        // 第一步：强制触发所有 FactoryBean 初始化，确保 Handler 全部注册到 tableMap
        initAllFactoryBeans();
        // 第二步：确保所有已注册的表数据已加载
        tableManager.ensureAllLoaded();
        this.startMonitor();
        log.info("Luban table loaded success :) table count: {}", tableManager.getCount());
        // 所有配置表数据已加载完毕，发布初始加载完成事件
        applicationContext.publishEvent(new TableLoadedEvent(applicationContext));
    }

    /**
     * 强制触发所有 TableRepositoryFactoryBean 初始化。
     * <p>
     * 遍历 BeanFactory 中所有 Bean 定义，通过 "&" 前缀获取 FactoryBean 实例，
     * 调用其 afterSingletonsInstantiated() 使其创建代理和 Handler 并注册到 tableMap。
     * 已初始化的 FactoryBean 会跳过（getObject 内部有 null check）。
     */
    private void initAllFactoryBeans() {
        if (applicationContext.getAutowireCapableBeanFactory() instanceof DefaultListableBeanFactory beanFactory) {
            for (String beanName : beanFactory.getBeanDefinitionNames()) {
                try {
                    // "&" 前缀获取 FactoryBean 本身（而非其产品对象）
                    Object factoryBean = beanFactory.getBean("&" + beanName);
                    if (factoryBean instanceof TableRepositoryFactoryBean<?> factory) {
                        factory.afterSingletonsInstantiated();
                    }
                } catch (Exception ignored) {
                    // 非 FactoryBean 的 bean 会抛异常，直接跳过
                }
            }
        }
    }

    /**
     * 开启文件监听
     */
    private void startMonitor() {
        long interval = TimeUnit.SECONDS.toMillis(properties.getInterval());
        if (interval <= 0) {
            log.warn("Invalid interval {}, using default 5 seconds", properties.getInterval());
            interval = TimeUnit.SECONDS.toMillis(5);
        }

        String path = properties.getPath();
        if (path == null || path.trim().isEmpty()) {
            log.warn("Path is not configured, table hotswap monitor disabled");
            return;
        }

        try {
            File tableDir;
            String tablePath;

            if (path.startsWith("classpath:") || path.startsWith("file:")) {
                Resource resource = resourceLoader.getResource(path);
                tableDir = resource.getFile();
            } else {
                // 相对路径或绝对路径
                tableDir = new File(path);
            }

            tablePath = tableDir.getAbsolutePath();

            // 验证目录
            if (!tableDir.exists()) {
                log.error("Table hotswap directory does not exist: {}", tablePath);
                return;
            }
            if (!tableDir.isDirectory()) {
                log.error("Table hotswap path is not a directory: {}", tablePath);
                return;
            }

            // 创建一个文件观察器用于处理文件的格式
            fileAlterationObserver = new FileAlterationObserver(tablePath,
                    FileFilterUtils.and(
                            FileFilterUtils.fileFileFilter(),
                            FileFilterUtils.or(
                                    FileFilterUtils.suffixFileFilter("json"),
                                    FileFilterUtils.suffixFileFilter("bytes")
                            )
                    ));
            //设置文件变化监听器
            FileAlterationListenerAdaptor listener = new FileAlterationListenerAdaptor() {
                @Override
                public void onFileCreate(File file) {
                    handleFileEvent(file);
                }

                @Override
                public void onFileChange(File file) {
                    handleFileEvent(file);
                }

                private void handleFileEvent(File file) {
                    long now = System.currentTimeMillis();
                    Long last = lastLoadTime.getOrDefault(file.getAbsolutePath(), 0L);

                    // 防抖：同一文件在 DEBOUNCE_TIME 内不重复加载
                    if (now - last < DEBOUNCE_TIME) {
                        return;
                    }

                    // 文件写入稳定性检查：文件可能正在被写入（如复制/保存中）
                    if (now - file.lastModified() < FILE_STABLE_TIME) {
                        log.debug("File {} may still being written, scheduling retry", file.getName());
                        retryScheduler.schedule(() -> doReload(file), RETRY_DELAY, TimeUnit.MILLISECONDS);
                        return;
                    }

                    doReload(file);
                }

                private void doReload(File file) {
                    String fileName = file.getName();
                    String fileBaseName = FilenameUtils.getBaseName(fileName);
                    Class<?> clazz = tableManager.getTableClass(fileBaseName);
                    if (clazz == null) {
                        log.warn("Table file reload fail, table info not exist -> {}", fileBaseName);
                        return;
                    }
                    CfgRepository<?, Serializable> repository = TableManager.getRepository(clazz);
                    if (repository == null) {
                        log.warn("Table file reload fail, Repository not exist -> {}", fileBaseName);
                        return;
                    }
                    if (!(repository instanceof Reloadable reloadable)) {
                        log.warn("Table file reload fail, Repository does not implement Reloadable -> {}", fileBaseName);
                        return;
                    }

                    int sizeBefore = repository.len();
                    try {
                        reloadable.reload();
                        int sizeAfter = repository.len();
                        if (sizeAfter == 0 && sizeBefore > 0) {
                            String errorMsg = "Reload resulted in empty data, old data preserved";
                            log.error("Table {} reload failed: {}", fileName, errorMsg);
                            applicationContext.publishEvent(TableReloadEvent.fail(applicationContext, fileName, clazz, repository, errorMsg));
                        } else {
                            applicationContext.publishEvent(TableReloadEvent.success(applicationContext, fileName, clazz, repository));
                            log.info("Table resource {} reload success. (size: {} -> {})", fileName, sizeBefore, sizeAfter);
                        }
                    } catch (Exception e) {
                        log.error("Table resource {} reload failed", fileName, e);
                        applicationContext.publishEvent(TableReloadEvent.fail(applicationContext, fileName, clazz, repository, e.getMessage()));
                    }

                    lastLoadTime.put(file.getAbsolutePath(), System.currentTimeMillis());
                }
            };
            fileAlterationObserver.addListener(listener);
            fileAlterationMonitor = new FileAlterationMonitor(interval, fileAlterationObserver);
            fileAlterationMonitor.start();
            monitorStarted = true;
            log.info("Table hotswap monitor started successfully. Interval: {}ms, Directory: {}", interval, tablePath);
        } catch (Exception e) {
            log.error("Start table hotswap monitor failed", e);
        }
    }

    /**
     * 停止文件监听，释放资源
     */
    public void stop() {
        retryScheduler.shutdownNow();
        if (fileAlterationMonitor != null) {
            try {
                fileAlterationMonitor.stop();
                log.info("Table hotswap monitor stopped successfully");
            } catch (Exception e) {
                log.error("Failed to stop table hotswap monitor", e);
            }
        }
        if (fileAlterationObserver != null) {
            try {
                fileAlterationObserver.destroy();
            } catch (Exception e) {
                log.error("Failed to destroy file alteration observer", e);
            }
        }
    }
}
