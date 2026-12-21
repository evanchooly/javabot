package javabot.web.views

import io.quarkus.test.junit.QuarkusTest
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import javabot.model.Change
import net.htmlparser.jericho.Source
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class ChangesViewTest : ViewsTest() {
    @Test
    fun changes() {
        createChanges(30)

        var output = ByteArrayOutputStream()
        var templateInstance =
            templateService.createChangesView(mockSessionToken(false), 0, null, null)
        var html = templateInstance.render()
        output.write(html.toByteArray())
        var source = Source(ByteArrayInputStream(output.toByteArray()))

        previousDisabled(source)
        nextDisabled(source)
        checkRange(source, 1, 30, 30)

        output = ByteArrayOutputStream()
        templateInstance =
            templateService.createChangesView(mockSessionToken(false), 0, "change 2", null)
        html = templateInstance.render()
        output.write(html.toByteArray())
        source = Source(ByteArrayInputStream(output.toByteArray()))

        previousDisabled(source)
        nextDisabled(source)
        checkRange(source, 1, 11, 11)
    }

    private fun createChanges(count: Int) {
        changeDao.deleteAll()
        for (i in 0..count - 1) {
            val change = Change("change " + i)
            change.changeDate = LocalDateTime.now()
            changeDao.save(change)
        }
    }

    @Test
    fun searchTextIsNotAPattern() {
        changeDao.deleteAll()
        changeDao.save(Change("println(x) changed"))
        changeDao.save(Change("println changed"))

        assertEquals(1, changeDao.count("(", null))
        assertEquals(1, changeDao.count("println(x)", null))
        assertEquals(0, changeDao.count("print.*", null))
        templateService.createChangesView(mockSessionToken(false), 0, "(", null).render()
    }

    @Test
    fun pageLinksKeepTheSearch() {
        createChanges(2 * TemplateService.ITEMS_PER_PAGE + 1)

        fun link(page: Int, message: String?, id: String) =
            render(templateService.createChangesView(null, page, message, null))
                .getElementById(id)
                .getFirstElement("a")
                .getAttributeValue("href")

        assertEquals("?page=2&message=change+", link(1, "change ", "nextPage"))
        assertEquals("?page=1&message=change+", link(2, "change ", "previousPage"))
        assertEquals("?page=2", link(1, null, "nextPage"))
    }
}
