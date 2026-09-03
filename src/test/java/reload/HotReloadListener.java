package reload;

import org.apache.commons.io.monitor.FileAlterationListenerAdaptor;

import java.io.File;

/**
 * 文件变更监听器（处理热加载逻辑）
 */
public class HotReloadListener extends FileAlterationListenerAdaptor {

    /**
     * 文件创建时触发
     */
    @Override
    public void onFileCreate(File file) {
        System.out.println("[新增] 文件：" + file.getAbsolutePath());
        doHotReload(file);
    }

    /**
     * 文件修改时触发（热加载核心）
     */
    @Override
    public void onFileChange(File file) {
        System.out.println("[修改] 文件：" + file.getAbsolutePath());
        doHotReload(file);
    }

    /**
     * 文件删除时触发
     */
    @Override
    public void onFileDelete(File file) {
        System.out.println("[删除] 文件：" + file.getAbsolutePath());
        // 可根据业务处理删除逻辑
    }

    // ==================== 热加载执行逻辑 ====================
    private void doHotReload(File file) {
        try {
            // 这里写你的热加载逻辑
            // 例如：重新加载配置文件、重新解析脚本、重新加载类等
            System.out.println("执行热加载成功：" + file.getName());
        } catch (Exception e) {
            System.err.println("热加载失败：" + e.getMessage());
        }
    }
}
