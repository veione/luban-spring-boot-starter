package com.think.luban.manager;

import com.think.luban.Reloadable;
import com.think.luban.TableDefinition;
import com.think.luban.loader.ITableLoader;
import com.think.luban.repository.CfgRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

public final class TableManager {
    private static final Logger log = LoggerFactory.getLogger(TableManager.class);
    private static final Map<Class<?>, CfgRepository<?, ?>> tableMap = new ConcurrentHashMap<>(64);
    private static final Map<String, Class<?>> tableNameMap = new ConcurrentHashMap<>(64);
    private final ITableLoader loader;
    private volatile boolean loaded = false;

    public TableManager(ITableLoader loader) {
        this.loader = loader;
    }

    public <T> void register(TableDefinition definition, CfgRepository<T, Serializable> repository) {
        Class<?> clazz = definition.getClazz();
        tableMap.put(clazz, repository);
        tableNameMap.put(definition.getTableFileName(), clazz);
        loaded = false;
    }

    public ITableLoader getLoader() {
        return loader;
    }

    public Class<?> getTableClass(String name) {
        return tableNameMap.get(name);
    }

    public static <T, ID extends Serializable, R extends CfgRepository<T, ID>> R getRepository(Class<T> clazz) {
        return (R) tableMap.get(clazz);
    }

    public int getCount() {
        return tableMap.size();
    }

    /**
     * 确保所有已注册的配置表数据已加载。
     * <p>
     * 遍历所有注册的 Repository，对未加载的表执行 reload。
     * 已加载的表不会重复加载（幂等）。
     */
    public void ensureAllLoaded() {
        if (loaded) {
            return;
        }
        for (Map.Entry<Class<?>, CfgRepository<?, ?>> entry : tableMap.entrySet()) {
            CfgRepository<?, ?> repo = entry.getValue();
            if (repo instanceof Reloadable reloadable && repo.len() == 0) {
                try {
                    reloadable.reload();
                    log.debug("Table [{}] loaded, size={}", entry.getKey().getSimpleName(), repo.len());
                } catch (Exception e) {
                    log.error("Table [{}] load failed", entry.getKey().getSimpleName(), e);
                }
            }
        }
        loaded = true;
        log.info("All {} tables ensured loaded.", tableMap.size());
    }

    public <T> Optional<T> findById(Class<T> clazz, Predicate<T> predicate) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return Optional.empty();
        }

        return repository.findById(predicate);
    }

    public <T> T findById(Class<T> clazz, Serializable id) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return null;
        }

        return repository.findById(id);
    }

    public <T> List<T> findAll(Class<T> clazz, Predicate<T> predicate) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return null;
        }

        return repository.getList(predicate);
    }

    public <T> List<T> findAll(Class<T> clazz) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return null;
        }

        return repository.getList();
    }

    public <T> long count(Class<T> clazz, Predicate<T> predicate) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return 0L;
        }

        return repository.count(predicate);
    }

    public <T> boolean exists(Class<T> clazz, Serializable id) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return false;
        }

        return repository.contains(id);
    }

    public <T> boolean exists(Class<T> clazz, Predicate<T> predicate) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return false;
        }

        return repository.contains(predicate);
    }

    /**
     * 是否包含
     *
     * @param clazz
     * @param id
     * @param <T>
     * @param <P>
     * @return
     */
    public static <T, P extends Serializable> boolean contains(Class<T> clazz, P id) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return false;
        }
        return repository.contains(id);
    }

    /**
     * 获取配置
     *
     * @param clazz
     * @param id
     * @param <T>
     * @param <P>
     * @return
     */
    public static <T, P extends Serializable> T getConfig(Class<T> clazz, P id) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return null;
        }
        return repository.findById(id);
    }

    /***
     * 获取配置
     * @param clazz
     * @param predicate
     * @param <T>
     * @return
     */
    public static <T> T getConfig(Class<T> clazz, Predicate<T> predicate) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return null;
        }
        List<T> list = repository.getList();
        Optional<T> o = list.stream().filter(predicate).findFirst();
        return o.orElse(null);

    }

    /**
     * 获取配置列表
     *
     * @param clazz
     */
    public static <T> List<T> getList(Class<T> clazz) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return null;
        }
        return repository.getList();
    }

    /**
     * 获取某个配置对象的属性
     * <pre>
     *     使用方法：
     *      Integer value = ConfigManager.getInstance().getValue(BattlePigExpConfig.class, 1, BattlePigExpConfig::getLevel);
     * </pre>
     *
     * @param clazz    配置class
     * @param id       配置对象的ID
     * @param function 对象函数
     * @param <T>      配置对象类型
     * @param <V>      配置对象
     * @param <P>      配置ID
     * @return
     */
    public static <T, V, P extends Serializable> T getValue(Class<V> clazz, P id, Function<V, T> function) {
        V config = getConfig(clazz, id);
        if (config != null) {
            return function.apply(config);
        }
        return null;
    }

    /**
     * 获取配置数据数量
     *
     * @param clazz
     * @param <T>
     * @return
     */
    public static <T> int size(Class<T> clazz) {
        CfgRepository<T, Serializable> repository = getRepository(clazz);
        if (repository == null) {
            return 0;
        }
        return repository.len();
    }
}

