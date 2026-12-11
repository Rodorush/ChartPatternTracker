package br.com.rodorush.chartpatterntracker.ui.screen.authentication

import br.com.rodorush.chartpatterntracker.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O toque em ENTRAR diz o que falta em cada campo. O formato do e-mail vem de um predicado
 * simples, no lugar do `Patterns.EMAIL_ADDRESS`, que não roda fora do Android.
 */
class LoginFieldErrorsTest {

    /** Formato de e-mail de mentira: tem arroba e nenhum espaço, como o `Patterns` exige. */
    private val temArroba: (String) -> Boolean = { "@" in it && " " !in it }

    @Test
    fun `os dois campos vazios pedem e-mail e senha`() {
        val erros = loginFieldErrors("", "", temArroba)

        assertEquals(R.string.login_email_required, erros.email)
        assertEquals(R.string.login_password_required, erros.password)
        assertFalse(erros.isValid)
    }

    @Test
    fun `campo so com espacos conta como vazio`() {
        val erros = loginFieldErrors("   ", "  ", temArroba)

        assertEquals(R.string.login_email_required, erros.email)
        assertEquals(R.string.login_password_required, erros.password)
    }

    @Test
    fun `e-mail mal formado avisa o formato`() {
        val erros = loginFieldErrors("fulano", "segredo", temArroba)

        assertEquals(R.string.login_email_invalid, erros.email)
        assertNull(erros.password)
        assertFalse(erros.isValid)
    }

    @Test
    fun `espaco que o teclado deixa no fim do e-mail nao o torna invalido`() {
        val erros = loginFieldErrors("fulano@exemplo.com ", "segredo", temArroba)

        assertNull(erros.email)
        assertTrue(erros.isValid)
    }

    @Test
    fun `so a senha vazia pede a senha`() {
        val erros = loginFieldErrors("fulano@exemplo.com", "", temArroba)

        assertNull(erros.email)
        assertEquals(R.string.login_password_required, erros.password)
    }

    @Test
    fun `campos certos liberam o login`() {
        val erros = loginFieldErrors("fulano@exemplo.com", "segredo", temArroba)

        assertNull(erros.email)
        assertNull(erros.password)
        assertTrue(erros.isValid)
    }
}
