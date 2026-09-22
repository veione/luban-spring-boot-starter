package com.think.luban.loader;

import com.think.luban.LuBanTableProperties;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;

/**
 * 表加载器接口
 *
 * @author veione
 * @version 1.0
 */
public interface ITableLoader {

    Object load(String file) throws IOException;

    String getPath();

    void setPath(String path);

    /**
     * 注入资源加载器（通常为 Spring 容器的 ResourceLoader），
     * 以便在 fat-jar / 非主线程等场景下正确解析 classpath: 资源。
     */
    void setResourceLoader(ResourceLoader resourceLoader);

    LuBanTableProperties.TableType getLoaderType();
}
