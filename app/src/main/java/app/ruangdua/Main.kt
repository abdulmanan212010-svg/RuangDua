package app.ruangdua

import android.app.*
import android.app.admin.*
import android.content.*
import android.content.pm.*
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.text.InputType
import android.widget.*
import hev.htproxy.TProxyService
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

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

class ApkProvider : ContentProvider() {
    override fun onCreate() = true
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri) = "application/vnd.android.package-archive"
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val name = uri.lastPathSegment ?: return null
        val f = File(context?.cacheDir, name)
        if (!f.exists()) return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }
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

        if (intent?.action == "INSTALL_APK" && inside) {
            installFromIntent(intent)
            return
        }

        if (!inside) {
            label("Pasang aplikasi ke ruang kedua tanpa login Google.")
            button("Pasang aplikasi") { pickPersonal() }
            label("")
            label("Setelah ruang kedua dibuat, buka RuangDua berikon koper untuk proxy.")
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
        button("Hapus aplikasi") { pickDelete() }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.action == "INSTALL_APK" && inside) installFromIntent(intent)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 2 && res == RESULT_OK) connect()
    }

    private fun connect() { startService(Intent(this, TProxyService::class.java)) }
    private fun label(t: String) = box.addView(TextView(this).apply { text = t; textSize = 18f })
    private fun button(t: String, f: () -> Unit) = box.addView(Button(this).apply { text = t; setOnClickListener { f() } })
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun pickPersonal() {
        val apps = packageManager.getInstalledApplications(0).filter {
            it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != packageName
        }.sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        if (apps.isEmpty()) return toast("Tidak ada aplikasi")
        val names = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Pasang ke ruang kedua").setItems(names) { _, n ->
            sendToWork(apps[n])
        }.show()
    }

    private fun sendToWork(app: ApplicationInfo) {
        toast("Menyalin...")
        Thread {
            runCatching {
                val files = (listOf(app.sourceDir) + (app.splitSourceDirs ?: emptyArray()))
                    .map { File(it) }
                    .filter { it.exists() }
                if (files.isEmpty()) error("APK tidak ditemukan")
                val uris = files.map { src ->
                    val dst = File(cacheDir, "${app.packageName}_${src.name}")
                    FileInputStream(src).use { i -> FileOutputStream(dst).use { o -> i.copyTo(o) } }
                    Uri.parse("content://app.ruangdua.apkprovider/${dst.name}")
                }
                val intent = Intent(this, MainActivity::class.java).apply {
                    action = "INSTALL_APK"
                    putExtra("uris", uris.map { it.toString() }.toTypedArray())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                uris.forEach { grantUriPermission(packageName, it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val cross = getSystemService(CrossProfileApps::class.java)
                val targets = cross.targetUserProfiles
                if (targets.isEmpty()) error("Ruang kedua belum ada")
                runOnUiThread { cross.startActivity(intent, targets[0], this) }
                runOnUiThread { toast("Mengirim ke ruang kedua...") }
            }.onFailure { e -> runOnUiThread { toast("Gagal: ${e.message}") } }
        }.start()
    }

    private fun installFromIntent(intent: Intent) {
        val uris = intent.getStringArrayExtra("uris") ?: return toast("Tidak ada berkas")
        toast("Memasang...")
        Thread {
            runCatching {
                val pi = packageManager.packageInstaller
                val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
                pi.openSession(id).use { s ->
                    uris.forEach { u ->
                        val uri = Uri.parse(u)
                        val name = uri.lastPathSegment ?: "base.apk"
                        contentResolver.openInputStream(uri)?.use { input ->
                            s.openWrite(name, 0, -1).use { out -> input.copyTo(out); s.fsync(out) }
                        } ?: error("Tidak bisa baca $name")
                    }
                    s.commit(status())
                }
                runOnUiThread { toast("Sedang dipasang. Cek notifikasi.") }
            }.onFailure { e -> runOnUiThread { toast("Gagal pasang: ${e.message}") } }
        }.start()
    }

    private fun pickDelete() {
        val apps = packageManager.getInstalledApplications(0).filter {
            it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != packageName
        }
        if (apps.isEmpty()) return toast("Tidak ada aplikasi")
        val names = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this).setItems(names) { _, n ->
            packageManager.packageInstaller.uninstall(apps[n].packageName, status())
        }.show()
    }

    private fun status() = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender
}
