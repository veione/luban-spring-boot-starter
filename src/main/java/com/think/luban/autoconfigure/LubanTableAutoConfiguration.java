package com.think.luban.autoconfigure;

import com.think.luban.LuBanTableListener;
import com.think.luban.LuBanTableProperties;
import com.think.luban.manager.TableManager;
import com.think.luban.loader.LuBanTableLoaderFactory;
import com.think.luban.regiser.TableScanImportBeanDefinitionRegister;
import com.think.luban.loader.ITableLoader;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ResourceLoader;

/**
 * 配置自动装配
 *
 * @author veione
 * @version 1.0
 */
@RequiredArgsConstructor
@AutoConfiguration
@EnableConfigurationProperties(LuBanTableProperties.class)
@Import(TableScanImportBeanDefinitionRegister.class)
public class LubanTableAutoConfiguration {
    private final LuBanTableProperties properties;

    @Bean
    public LuBanTableLoaderFactory luBanTableLoaderFactory() {
        return new LuBanTableLoaderFactory();
    }

    @Bean
    public TableManager tables(LuBanTableLoaderFactory loaderFactory, ResourceLoader resourceLoader) {
        ITableLoader tableLoader = loaderFactory.getTableLoader(properties.getType());
        tableLoader.setPath(properties.getPath());
        // 使用 Spring 容器的 ResourceLoader，保证在 fat-jar / 非主线程下能正确解析 classpath: 资源
        tableLoader.setResourceLoader(resourceLoader);
        return new TableManager(tableLoader);
    }

    @Bean(destroyMethod = "stop")
    public LuBanTableListener luBanTableListener(TableManager tableManager,
                                                 ApplicationContext applicationContext,
                                                 ResourceLoader resourceLoader) {
        return new LuBanTableListener(properties, tableManager, applicationContext, resourceLoader);
    }
}
