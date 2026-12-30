package com.think.luban.repository;

import com.think.luban.loader.ITableLoader;
import luban.ByteBuf;
import org.springframework.context.ApplicationContext;

import java.io.Serializable;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Default table repository proxy handler.
 *
 * @param <T>
 * @author veione
 */
public class ByteTableRepositoryInvocationHandler<T> extends AbstractTableRepositoryInvocationHandler<T> {

    public ByteTableRepositoryInvocationHandler(ApplicationContext applicationContext, Class<T> clazz) {
        super(applicationContext, clazz);
    }

    @Override
    public synchronized void reload() {
        ITableLoader loader = tableManager.getLoader();
        String tableFileName = definition.getTableFileName();

        try {
            ByteBuf buf = (ByteBuf) loader.load(tableFileName);
            if (buf == null) {
                return;
            }
            Method method = tableClazz.getMethod("deserialize", ByteBuf.class);

            Map<Serializable, T> newItems = new HashMap<>(64);
            for (int n = buf.readSize(); n > 0; --n) {
                Object item = method.invoke(null, buf);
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
