package javabot.web.views

import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.Test

@QuarkusTest
class JavadocAdminViewTest : ViewsTest() {

    @Test
    fun render() {
        render(templateService.createJavadocAdminView(mockSessionToken(false)))
    }
}
