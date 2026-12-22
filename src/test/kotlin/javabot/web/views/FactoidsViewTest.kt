package javabot.web.views

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDateTime
import javabot.dao.FactoidDao
import javabot.model.Factoid
import net.htmlparser.jericho.Source
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class FactoidsViewTest : ViewsTest() {
    @Inject private lateinit var factoidDao: FactoidDao

    @Test
    fun singleFactoid() {
        createFactoids(1)
        val source = render(0, Factoid())
        previousDisabled(source)
        nextDisabled(source)
        checkRange(source, 1, 1, 1)
    }

    @Test
    fun factoidFilter() {
        createFactoids(10)
        var source = render(0, Factoid("name 1", "", ""))

        previousDisabled(source)
        nextDisabled(source)
        checkRange(source, 1, 1, 1)

        source = render(0, Factoid("", "value 1", ""))
        previousDisabled(source)
        nextDisabled(source)
        checkRange(source, 1, 1, 1)

        source = render(0, Factoid("", "", "userName 1"))
        previousDisabled(source)
        nextDisabled(source)
        checkRange(source, 1, 1, 1)
    }

    @Test
    fun filterMatchesAPartOfTheText() {
        createFactoids(10)
        datastore.save(Factoid("a.b (c)", "other", "someone"))

        checkRange(render(0, Factoid("AME 1", "", "")), 1, 1, 1)
        checkRange(render(0, Factoid("name", "", "")), 1, 10, 10)
        checkRange(render(0, Factoid("", "alue 3", "")), 1, 1, 1)
        checkRange(render(0, Factoid("name", "", "me 4")), 1, 1, 1)
        // plain text, not a pattern
        checkRange(render(0, Factoid(".b (", "", "")), 1, 1, 1)
        checkRange(render(0, Factoid("n.me", "", "")), 0, 0, 0)
    }

    @Test
    fun factoidBadFilter() {
        createFactoids(10)
        val source = render(0, Factoid("bad filter", "", ""))

        previousDisabled(source)
        nextDisabled(source)
        checkRange(source, 0, 0, 0)
    }

    @Test
    fun pageLinksKeepTheFilter() {
        repeat(TemplateService.ITEMS_PER_PAGE + 1) {
            datastore.save(Factoid("paged $it", "value", "a & b"))
        }
        val source = render(1, Factoid("", "", "a & b"))
        factoidDao.deleteAll()
        val link = source.getElementById("nextPage").getFirstElement("a").getAttributeValue("href")
        assertEquals("?page=2&name=&value=&userName=a+%26+b", link)
    }

    @Test
    fun twoFactoidPages() {
        val itemCount = (TemplateService.ITEMS_PER_PAGE * 1.5).toInt()
        createFactoids(itemCount)

        var source = render(0, Factoid())
        previousDisabled(source)
        nextEnabled(source)
        checkRange(source, 1, TemplateService.ITEMS_PER_PAGE, itemCount)

        source = render(2, Factoid())
        previousEnabled(source)
        nextDisabled(source)
        checkRange(source, TemplateService.ITEMS_PER_PAGE + 1, itemCount, itemCount)

        source = render(3, Factoid())
        previousEnabled(source)
        nextDisabled(source)
        checkRange(source, TemplateService.ITEMS_PER_PAGE + 1, itemCount, itemCount)
    }

    @Throws(IOException::class)
    private fun render(page: Int, filter: Factoid): Source {
        val output = ByteArrayOutputStream()
        val templateInstance =
            templateService.createFactoidsView(mockSessionToken(false), page, filter)
        val html = templateInstance.render()
        output.write(html.toByteArray())
        return Source(ByteArrayInputStream(output.toByteArray()))
    }

    private fun createFactoids(count: Int) {
        factoidDao.deleteAll()
        for (i in 0 until count) {
            val factoid = Factoid("name $i", "value $i", "userName $i")
            factoid.updated = LocalDateTime.now()
            factoidDao.save(factoid)
        }
    }
}
