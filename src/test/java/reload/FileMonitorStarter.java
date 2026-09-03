package reload;

import org.apache.commons.io.filefilter.FileFilterUtils;
import org.apache.commons.io.monitor.FileAlterationMonitor;
import org.apache.commons.io.monitor.FileAlterationObserver;

import java.io.File;

public class FileMonitorStarter {

    public static void main(String[] args) throws Exception {
        // 1. 需要监听的目录（支持相对路径/绝对路径）
        String monitorDir = "E:\\pj\\ocean-server\\game-server\\target\\classes\\tables";

        // 2. 轮询间隔时间（毫秒）：500ms 检查一次文件变化
        long interval = 500;

        // 3. 创建监听器（递归监听所有子目录 + 所有文件）
        FileAlterationObserver observer = new FileAlterationObserver(new File(monitorDir),
                FileFilterUtils.and(
                        FileFilterUtils.fileFileFilter(),
                        FileFilterUtils.or(
                                FileFilterUtils.suffixFileFilter("json"),
                                FileFilterUtils.suffixFileFilter("bytes")
                        )
                ));
        // 4. 绑定自定义事件处理器
        observer.addListener(new HotReloadListener());

        // 5. 创建监控器
        FileAlterationMonitor monitor = new FileAlterationMonitor(interval, observer);

        // 6. 启动监听
        monitor.start();
        System.out.println("文件热加载监听已启动，监听目录：" + new File(monitorDir).getAbsolutePath());

        // 让主线程保持运行（生产环境可使用 Spring 等容器保持运行）
        Thread.sleep(Long.MAX_VALUE);
    }
}
