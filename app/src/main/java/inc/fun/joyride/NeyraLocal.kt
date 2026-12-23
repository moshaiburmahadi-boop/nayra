package inc.`fun`.joyride

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityNodeInfo
import inc.`fun`.joyride.skydive.SkydiveWindows
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Calls, contacts, messages and the log stay on the phone. Nothing here goes to Gemini. */
class NeyraLocal(private val a: Activity, private val reply: (String) -> Unit) {
    private val store = a.getSharedPreferences("neyra", Activity.MODE_PRIVATE)
    private fun time(ms: Long) = SimpleDateFormat("dd/MM hh:mm a", Locale.US).format(Date(ms))

    fun log(text: String) {
        val lines = store.getString("log", "")!!.lines().filter { it.isNotBlank() }.takeLast(29)
        store.edit().putString("log", (lines + "${time(System.currentTimeMillis())}  $text").joinToString("\n")).apply()
    }

    private fun show(title: String, body: String) {
        AlertDialog.Builder(a).setTitle(title).setMessage(body).setPositiveButton("OK", null).show()
    }

    fun handle(task: String, ax: SkydiveWindows, venom: Boolean): Boolean {
        val i = RegexOption.IGNORE_CASE
        if (Regex("ki ki kor|কী কী কর|কি কি কর|action log", i).containsMatchIn(task)) {
            show("Ajker kaj", store.getString("log", "")!!.ifBlank { "Kichu nei" })
            return true
        }
        if (Regex("call dicchilo|missed call|কল দিছিল|কল দিয়েছিল|কল দিচ্ছিল|মিসড কল", i).containsMatchIn(task)) {
            missed(); return true
        }
        val message = Regex("^(.+?)\\s*(?:কে|ke)\\s+(?:মেসেজ|message|msg)\\s*(?:দাও|dao|পাঠাও|pathao)?\\s*(?:যে|je|:)?\\s+(.+)$", i).find(task)
        if (message != null) {
            val (name, text) = message.destructured
            val (who, number) = contact(name) ?: return true
            val go = { whatsapp(ax, who, number, text) }
            if (venom) go() else AlertDialog.Builder(a).setTitle("$who ke pathabo?").setMessage(text)
                .setPositiveButton("Pathao") { _, _ -> go() }.setNegativeButton("Na", null).show()
            return true
        }
        val call = Regex("^(.+?)\\s*(?:কে|ke)\\s+(?:কল|ফোন|call|phone)", i).find(task) ?: return false
        val (who, number) = contact(call.groupValues[1]) ?: return true
        call(who, number)
        return true
    }

    private fun contact(name: String): Pair<String, String>? {
        val found = linkedMapOf<String, String>()
        try {
            a.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
                while (it.moveToNext()) {
                    val n = it.getString(0) ?: continue
                    val number = it.getString(1) ?: continue
                    if (n.equals(name.trim(), true)) return n to number
                    if (n.contains(name.trim(), true)) found.putIfAbsent(n, number)
                }
            }
        } catch (e: SecurityException) { reply("Contacts permission din"); return null }
        if (found.size == 1) return found.entries.first().toPair()
        reply(if (found.isEmpty()) "$name nam-e contact pai ni" else "Onek gula mil: ${found.keys.take(5).joinToString()}")
        return null
    }

    private fun call(who: String, number: String) {
        try {
            val sims = a.getSystemService(TelecomManager::class.java).callCapablePhoneAccounts
            if (sims.size < 2) return reply("SIM 2 pai ni")
            a.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
                .putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, sims[1]))
            log("$who ke SIM 2 theke call")
        } catch (e: SecurityException) { reply("Phone permission din") }
    }

    private fun missed() {
        try {
            val out = StringBuilder()
            a.contentResolver.query(CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.DATE),
                "${CallLog.Calls.TYPE}=? AND ${CallLog.Calls.DATE}>?",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString(), (System.currentTimeMillis() - 43_200_000L).toString()),
                "${CallLog.Calls.DATE} DESC")?.use {
                while (it.moveToNext()) {
                    val who = it.getString(0)?.takeIf { n -> n.isNotBlank() } ?: it.getString(1)
                    out.append("$who, ${(System.currentTimeMillis() - it.getLong(2)) / 60000} minute age\n")
                }
            }
            show("Missed call (12 ghonta)", out.toString().ifBlank { "Kono missed call nei" })
        } catch (e: SecurityException) { reply("Call log permission din") }
    }

    private fun whatsapp(ax: SkydiveWindows, who: String, number: String, text: String) {
        var digits = number.filter { it.isDigit() }
        if (digits.startsWith("01")) digits = "88$digits"
        a.startActivity(Intent(Intent.ACTION_VIEW,
            Uri.parse("https://wa.me/$digits?text=${Uri.encode(text)}")).setPackage("com.whatsapp"))
        android.os.Handler(a.mainLooper).postDelayed({
            val send = ax.rootInActiveWindow?.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send")?.firstOrNull()
            if (send?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) log("$who ke WhatsApp message")
            else reply("Send button pai ni, nije chapun")
        }, 3000)
    }
}
