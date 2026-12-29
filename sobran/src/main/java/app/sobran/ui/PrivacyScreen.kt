package app.sobran.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.sobran.BuildConfig
import app.sobran.data.L

/** The privacy policy inside the app: RuStore and AppGallery ask for it here as well as on the store page. */
@Composable
fun PrivacyScreen() {
    val ctx = LocalContext.current
    val withPc = !BuildConfig.PLAY
    val parts = buildList {
        add(L("Что хранится", "What is stored") to L(
            "Дневник, привычки, миссии, сведения о платежах, фотографии, документы, места хранения и настройки. Всё это лежит в памяти вашего телефона.",
            "Your journal, habits, missions, payment records, photos, documents, storage places and settings. All of it stays in your phone's storage."))
        add(L("Кому передаётся", "Who receives it") to L(
            "Никому. Регистрации нет, рекламы нет, записи не отправляются разработчику.",
            "Nobody. There is no account and no advertising, and your entries are not sent to the developer."))
        add(L("Сканирование и файлы", "Scanning and files") to L(
            "Сканер документов открывают сервисы Google Play, фото и файлы — системные окна Android. Они работают по правилам своих поставщиков.",
            "The document scanner is opened by Google Play services; photos and files by Android itself. They follow their providers' own terms."))
        if (withPc) add(L("Связь с компьютером", "Computer connection") to L(
            "Включается только вами. Данные идут на выбранный компьютер по домашней сети, после ввода кода. Копию на компьютере удаляйте отдельно.",
            "Only when you turn it on. Data goes to your computer over the home network after you enter a code. Delete the copy on the computer separately."))
        if (withPc) add(L("Покупка Ultra", "Buying Ultra") to L(
            "Оплату принимает внешний платёжный сервис. Ваш e-mail нужен, чтобы прислать ключ. Ключ проверяется на телефоне без интернета.",
            "Payment is taken by an external provider. Your e-mail is used to send the key. The key is checked on the phone, offline."))
        add(L("Как удалить", "How to delete") to L(
            "Удалите приложение или очистите его данные в настройках Android. Резервные копии и файлы, которые вы сохранили сами, удаляются отдельно.",
            "Uninstall the app or clear its data in Android settings. Backups and files you saved yourself are deleted separately."))
        val who = listOf(BuildConfig.DEVELOPER_NAME, BuildConfig.SUPPORT_EMAIL).filter { it.isNotBlank() }.joinToString(" · ")
        if (who.isNotEmpty()) add(L("Ответственный и вопросы", "Responsible person and questions") to who)
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        parts.forEach { (title, text) ->
            item { Text(title, style = MaterialTheme.typography.titleMedium); Text(text, style = MaterialTheme.typography.bodyMedium) }
        }
        if (BuildConfig.PRIVACY_URL.isNotBlank()) item {
            OutlinedButton(onClick = {
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL))) }
                catch (_: ActivityNotFoundException) { Toast.makeText(ctx, L("Нет браузера", "No browser found"), Toast.LENGTH_SHORT).show() }
            }) { Text(L("Полная политика на сайте", "Full policy on the website")) }
        }
    }
}
