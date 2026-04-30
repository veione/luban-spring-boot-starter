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
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.Serializable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Slf4j
@RequiredArgsConstructor
@Component
public class LuBanTableListener implements ApplicationListener<ContextRefreshedEvent> {
    private final LuBanTableProperties properties;
    private final TableManager tableManager;
    private FileAlterationObserver fileAlterationObserver;
    private FileAlterationMonitor fileAlterationMonitor;
    private ApplicationContext applicationContext;
    private final ResourceLoader resourceLoader;
    private final Map<String, Long> lastLoadTime = new ConcurrentHashMap<>();
    private static final long DEBOUNCE_TIME = 500; // 500ms 防抖
    private volatile boolean monitorStarted = false; // 防止重复启动

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        this.applicationContext = event.getApplicationContext();
        if (!monitorStarted) {
            this.startMonitor();
            log.info("Luban table loaded success :)");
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
            fileAlterationObserver.addListener(new FileAlterationListenerAdaptor() {
                @Override
                public void onFileChange(File file) {
                    long now = System.currentTimeMillis();
                    Long last = lastLoadTime.getOrDefault(file.getAbsolutePath(), 0L);

                    if (now - last < DEBOUNCE_TIME) {
                        return;
                    }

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
                    reloadable.reload();
                    applicationContext.publishEvent(new TableReloadEvent(applicationContext, fileName, clazz, repository));
                    lastLoadTime.put(file.getAbsolutePath(), now);
                    log.info("Table resource {} reload success.", fileName);
                }
            });
            fileAlterationMonitor = new FileAlterationMonitor(interval, fileAlterationObserver);
            fileAlterationMonitor.start();
            monitorStarted = true;
            log.info("Table hotswap monitor started successfully. Interval: {}ms, Directory: {}", interval, tablePath);
        } catch (Exception e) {
            log.error("Start table hotswap monitor failed", e);
        }
    }

    @EventListener
    public void onContextClosedEvent(ContextClosedEvent event) {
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