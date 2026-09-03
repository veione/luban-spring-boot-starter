package com.think.luban;

import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ApplicationContextEvent;

/**
 * 配置表初始加载完成事件。
 * <p>
 * 所有配置表数据加载完毕后发布，监听此事件可确保 TableManager 中数据已就绪。
 * <pre>
 * &#64;EventListener
 * public void onTableLoaded(TableLoadedEvent event) {
 *     // 此时 TableManager.getList(Xxx.class) 已可正常获取数据
 * }
 * </pre>
 *
 * @author veione
 */
public class TableLoadedEvent extends ApplicationContextEvent {

    public TableLoadedEvent(ApplicationContext source) {
        super(source);
    }
}
