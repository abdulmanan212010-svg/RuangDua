package app.ruangdua

import android.app.*
import android.app.admin.*
import android.content.*
import android.content.pm.*
import android.net.VpnService
import android.os.Bundle
import android.text.InputType
import android.widget.*
import hev.htproxy.TProxyService
import java.io.File

fun enable(c: Context) {
    val d = c.getSystemService(DevicePolicyManager::class.java)
    if (!d.isProfileOwnerApp(c.packageName)) return
    val a = ComponentName(c, Admin::class.java)
    d.setProfileName(a, "RuangDua")
    d.setProfileEnabled(a)
}

class Admin : DeviceAdminReceiver() {
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) = enable(context)
}

class MainActivity : Activity() {
    private lateinit var box: LinearLayout
    private val prefs by lazy { getSharedPreferences("proxy", 0) }
    private val inside get() = getSystemService(DevicePolicyManager::class.java).isProfileOwnerApp(packageName)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enable(this)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 120, 40, 120) }
        setContentView(ScrollView(this).apply { addView(box) })
        if (!inside) {
            label("Buka RuangDua yang berikon koper untuk mengelola isinya.")
            button("Buat ruang kedua") {
                val i = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
                    .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, ComponentName(this, Admin::class.java))
                runCatching { startActivityForResult(i, 1) }.onFailure { toast("HP ini tidak mendukung") }
            }
            return
        }
        label("Proxy SOCKS5")
        val fields = listOf("host", "port", "user", "pass").map { key ->
            key to EditText(this).apply {
                hint = key; setText(prefs.getString(key, ""))
                if (key == "pass") inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                box.addView(this)
            }
        }
        button("Sambungkan") {
            prefs.edit().apply { fields.forEach { putString(it.first, it.second.text.toString().trim()) } }.apply()
            val ask = VpnService.prepare(this)
            if (ask != null) startActivityForResult(ask, 2) else connect()
        }
        button("Putuskan") { startService(Intent(this, TProxyService::class.java).setAction("STOP")) }
        button("Pasang aplikasi") { pick(true) }
        button("Hapus aplikasi") { pick(false) }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 2 && res == RESULT_OK) connect()
    }

    private fun connect() { startService(Intent(this, TProxyService::class.java)) }
    private fun label(t: String) = box.addView(TextView(this).apply { text = t; textSize = 18f })
    private fun button(t: String, f: () -> Unit) = box.addView(Button(this).apply { text = t; setOnClickListener { f() } })
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun pick(install: Boolean) {
        val apps = packageManager.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES).filter {
            val here = it.flags and ApplicationInfo.FLAG_INSTALLED != 0
            it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != packageName && here != install
        }
        if (apps.isEmpty()) return toast("Tidak ada aplikasi")
        val names = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this).setItems(names) { _, n ->
            if (install) install(apps[n]) else packageManager.packageInstaller.uninstall(apps[n].packageName, status())
        }.show()
    }

    private fun status() = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender

    private fun install(app: ApplicationInfo) {
        toast("Memasang...")
        Thread {
            runCatching {
                val pi = packageManager.packageInstaller
                val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
                pi.openSession(id).use { s ->
                    (listOf(app.sourceDir) + (app.splitSourceDirs ?: emptyArray())).forEach { path ->
                        val f = File(path)
                        s.openWrite(f.name, 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                    }
                    s.commit(status())
                }
            }.onFailure { e -> runOnUiThread { toast("Gagal: ${e.message}") } }
        }.start()
    }
}
