package com.think.luban.loader;

import com.think.luban.LuBanTableProperties;

import java.util.EnumMap;
import java.util.Map;

/**
 * 配置表加载器工厂
 *
 * @author veione
 * @version 1.0
 */
public class LuBanTableLoaderFactory {
    private final Map<LuBanTableProperties.TableType, ITableLoader> loaderMap = new EnumMap<>(LuBanTableProperties.TableType.class);

    public LuBanTableLoaderFactory() {
        loaderMap.put(LuBanTableProperties.TableType.JSON, new JsonTableLoader());
        loaderMap.put(LuBanTableProperties.TableType.BYTE, new ByteTableLoader());
    }

    public ITableLoader getTableLoader(LuBanTableProperties.TableType type) {
        return loaderMap.get(type);
    }
}
