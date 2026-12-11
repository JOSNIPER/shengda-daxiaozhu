package cc.ccwu.johan.daxiaozhu.net

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * 网络故障诊断。
 *
 * 学校的教务系统（jw.shengda.edu.cn）/ 统一认证（cas.shengda.edu.cn）通常**只允许校园网访问**，
 * 用流量或校外 WiFi 时表现就是 DNS 解析不了、连接被拒、握手超时。
 * 以前这些异常被原样抛给界面，用户只看到「Failed to connect to /10.x.x.x」，
 * 根本不知道是自己没连校园网 —— 这里把判断和话术统一收口。
 */
object NetDiag {

    /** 异常链里是否属于「根本连不上」（而不是服务器返回了错误码）。 */
    fun isUnreachable(e: Throwable): Boolean {
        var t: Throwable? = e
        var depth = 0
        while (t != null && depth < 8) {
            when (t) {
                is UnknownHostException,          // DNS 解析失败：最常见，校外访问内网域名
                is ConnectException,              // 连接被拒
                is SocketTimeoutException,        // 连接/读取超时
                is NoRouteToHostException,        // 路由不可达
                is SSLException -> return true    // 握手失败（校园网强制证书时常见）
            }
            val m = t.message?.lowercase().orEmpty()
            if (m.contains("unable to resolve host") ||
                m.contains("failed to connect") ||
                m.contains("connect timed out") ||
                m.contains("connection refused") ||
                m.contains("network is unreachable")
            ) return true
            t = t.cause
            depth++
        }
        return false
    }

    /**
     * 转成给用户看的话。
     * 网络不通时明确说出「大概是没连校园网」，并给出下一步动作 ——
     * 比一句「登录失败」有用得多。
     */
    fun friendly(e: Throwable, fallback: String): String {
        if (isUnreachable(e)) {
            return "连不上教务系统。\n\n教务系统一般只允许校内网络访问 —— " +
                "请先连上校园 WiFi（在校外需先连学校 VPN），再点重试。\n\n" +
                "如果已经连着校园网仍然失败，可能是教务系统正在维护。"
        }
        return e.message?.takeIf { it.isNotBlank() } ?: fallback
    }
}
