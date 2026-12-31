package hev.htproxy

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.File

class TProxyService : VpnService() {
    private external fun TProxyStartService(config: String, fd: Int)
    private external fun TProxyStopService()
    private external fun TProxyIsRunning(): Boolean
    private external fun TProxyGetStats(): LongArray
    private var tun: ParcelFileDescriptor? = null

    companion object { init { System.loadLibrary("hev-socks5-tunnel") } }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopTunnel()
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        val p = getSharedPreferences("proxy", 0)
        fun q(k: String) = "'" + p.getString(k, "")!!.replace("'", "''") + "'"
        var yml = "tunnel:\n  mtu: 8500\nsocks5:\n  address: ${q("host")}\n" +
            "  port: ${p.getString("port", "")!!.toIntOrNull() ?: 1080}\n  udp: 'udp'\n"
        if (!p.getString("user", "").isNullOrEmpty()) yml += "  username: ${q("user")}\n  password: ${q("pass")}\n"
        yml += "mapdns:\n  address: 198.18.0.2\n  port: 53\n  network: 100.64.0.0\n  netmask: 255.192.0.0\n  cache-size: 10000\n"
        val file = File(filesDir, "tunnel.yml").apply { writeText(yml) }
        tun = Builder().setSession("RuangDua").setMtu(8500)
            .addAddress("198.18.0.1", 32).addRoute("0.0.0.0", 0)
            .addAddress("fc00::1", 128).addRoute("::", 0)
            .addDnsServer("198.18.0.2")
            .addDisallowedApplication(packageName)
            .establish()
        tun?.let { TProxyStartService(file.absolutePath, it.fd) }
        return START_STICKY
    }

    private fun stopTunnel() {
        if (tun == null) return
        TProxyStopService()
        tun?.close(); tun = null
    }

    override fun onRevoke() { stopTunnel(); stopSelf() }
    override fun onDestroy() { stopTunnel() }
}
