package com.think.luban.repository;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.think.luban.loader.ITableLoader;
import org.springframework.context.ApplicationContext;

import java.io.Serializable;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Default table repository proxy handler.
 *
 * @author veione
 */
public class JsonTableRepositoryInvocationHandler<T> extends AbstractTableRepositoryInvocationHandler<T> {

    public JsonTableRepositoryInvocationHandler(ApplicationContext applicationContext, Class<T> clazz) {
        super(applicationContext, clazz);
    }

    @Override
    public synchronized void reload() {
        ITableLoader loader = tableManager.getLoader();
        String tableFileName = definition.getTableFileName();

        try {
            JsonElement buf = (JsonElement) loader.load(tableFileName);
            if (buf == null) {
                return;
            }
            Method method = tableClazz.getMethod("deserialize", JsonObject.class);

            Map<Serializable, T> newItems = new HashMap<>(64);
            for (JsonElement ele : buf.getAsJsonArray()) {
                Object item = method.invoke(null, ele.getAsJsonObject());
                Serializable id = definition.getIdValue(item);
                if (newItems.containsKey(id)) {
                    throw new IllegalArgumentException(String.format("Table %s id %s duplicated", tableFileName, id));
                }
                newItems.put(id, (T) item);
            }
            replaceItems(newItems);
        } catch (Exception e) {
            logger.error("配置表读取失败 {} :(, 保留旧数据", tableFileName, e);
        }
    }
}
