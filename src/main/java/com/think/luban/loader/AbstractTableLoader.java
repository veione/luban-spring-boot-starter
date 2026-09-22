package com.think.luban.loader;

import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class AbstractTableLoader implements ITableLoader {
    protected String path;

    /**
     * 默认使用「当前类所在的 ClassLoader」，比裸的线程上下文 ClassLoader 更可靠，
     * 能被 Spring 容器的 ResourceLoader 覆盖（见 setResourceLoader）。
     */
    protected ResourceLoader resourceLoader =
            new DefaultResourceLoader(AbstractTableLoader.class.getClassLoader());

    @Override
    public String getPath() {
        return path;
    }

    @Override
    public void setPath(String path) {
        this.path = path;
    }

    @Override
    public void setResourceLoader(ResourceLoader resourceLoader) {
        if (resourceLoader != null) {
            this.resourceLoader = resourceLoader;
        }
    }

    /**
     * 解析资源位置，兼容以下几种配置：
     * <ul>
     *     <li>{@code classpath:tables/xxx} —— classpath 资源</li>
     *     <li>{@code file:/data/xxx} —— 显式文件系统路径</li>
     *     <li>{@code /data/xxx} 或 {@code tables/xxx} —— 普通（绝对/相对）文件系统路径</li>
     * </ul>
     * 注意：当注入的是 Spring 容器的 ResourceLoader（ApplicationContext）时，
     * 无前缀路径会被当成 classpath 资源解析，导致读不到外部文件，
     * 因此这里在找不到时再回退按文件系统解析一次。
     */
    protected Resource resolveResource(String location) {
        Resource resource = resourceLoader.getResource(location);
        if (resource.exists()) {
            return resource;
        }
        boolean hasScheme = location.startsWith("classpath:")
                || location.startsWith("file:")
                || location.startsWith("http:")
                || location.startsWith("https:");
        if (!hasScheme) {
            Resource fileResource = resourceLoader.getResource("file:" + location);
            if (fileResource.exists()) {
                return fileResource;
            }
        }
        if (log.isDebugEnabled()) {
            log.debug("Resource not found -> location=[{}], resourceLoader=[{}], resolved=[{}]",
                    location, resourceLoader.getClass().getName(), resource.getDescription());
        }
        return resource;
    }
}
