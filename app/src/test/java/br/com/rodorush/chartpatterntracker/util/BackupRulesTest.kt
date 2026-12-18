package br.com.rodorush.chartpatterntracker.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * O aceite do aviso de risco vale para o aparelho, e por isso o arquivo de [AppPreferences] fica
 * fora do backup e da transferência. Quem renomear o arquivo sem mexer nas regras quebra este teste.
 */
class BackupRulesTest {

    private val prefsFile = "${AppPreferences.FILE_NAME}.xml"

    @Test
    fun `app_prefs fica fora do backup na nuvem a partir do Android 12`() {
        assertTrue(excludesPrefs("data_extraction_rules.xml", section = "cloud-backup"))
    }

    @Test
    fun `app_prefs fica fora da transferencia de aparelho a partir do Android 12`() {
        assertTrue(excludesPrefs("data_extraction_rules.xml", section = "device-transfer"))
    }

    @Test
    fun `app_prefs fica fora do backup do Android 9 ao 11`() {
        assertTrue(excludesPrefs("backup_rules.xml", section = "full-backup-content"))
    }

    @Test
    fun `manifesto aponta as duas regras de backup`() {
        // Sem os atributos, o Android ignora os XML e manda o app inteiro para o backup.
        val application = parse("src/main/AndroidManifest.xml")
            .getElementsByTagName("application").item(0) as Element
        assertEquals("@xml/data_extraction_rules", application.getAttribute("android:dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttribute("android:fullBackupContent"))
    }

    /** Se a seção [section] de `res/xml/[rulesFile]` exclui o arquivo de [AppPreferences]. */
    private fun excludesPrefs(rulesFile: String, section: String): Boolean {
        val document = parse("src/main/res/xml/$rulesFile")
        val sections = document.getElementsByTagName(section)
        return (0 until sections.length).any { i ->
            val excludes = (sections.item(i) as Element).getElementsByTagName("exclude")
            (0 until excludes.length).any { j ->
                val exclude = excludes.item(j) as Element
                exclude.getAttribute("domain") == "sharedpref" && exclude.getAttribute("path") == prefsFile
            }
        }
    }

    // O Gradle roda o teste de unidade no diretório do módulo (app/).
    private fun parse(path: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
}
