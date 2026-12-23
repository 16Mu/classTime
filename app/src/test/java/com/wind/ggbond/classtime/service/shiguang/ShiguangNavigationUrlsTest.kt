package com.wind.ggbond.classtime.service.shiguang

import com.google.gson.Gson
import com.google.protobuf.CodedOutputStream
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class ShiguangNavigationUrlsTest {
    private val timetable = "http://jwxt.cqepc.edu.cn/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151&layout=default"
    private val callback = "https://auth.cqepc.edu.cn/cas/login?service=http%3A%2F%2Fjwxt.cqepc.edu.cn%2Fjwglxt%2Fkbcx%2Fxskbcx_cxXskbcxIndex.html%3Fgnmkdm%3DN2151%26layout%3Ddefault"
    private val binding = ShiguangSessionBinding("school", "测试学校", "adapter", "测试适配", "test.js",
        callback, timetable, 1)

    @Test
    fun `已绑定账号优先使用既有的完整课表回调入口`() {
        assertEquals(callback, ShiguangNavigationUrls.startUrl(binding, callback))
        val nested = "https://auth.example.edu/login?service=https%3A%2F%2Fportal.example.edu%2Fsso%3Fredirect%3D%252Ftimetable%253Fterm%253Dautumn%2523week&mode=student#continue"
        assertEquals(nested, ShiguangNavigationUrls.startUrl(binding.copy(loginUrl = nested), nested))
    }

    @Test
    fun `兼容其他返回参数和单页应用片段内的回调`() {
        listOf("redirect_uri", "redirect", "returnUrl", "callback", "next").forEach { key ->
            val url = "https://sso.example.edu/login?$key=%2Ftimetable%3Fterm%3Dautumn%23week"
            assertEquals(url, ShiguangNavigationUrls.startUrl(binding, url))
        }
        val url = "https://sso.example.edu/#/login?service=https%3A%2F%2Fportal.example.edu%2Ftimetable"
        assertEquals(url, ShiguangNavigationUrls.startUrl(binding, url))
    }

    @Test
    fun `普通登录入口沿用绑定课表而首次导入使用学校入口`() {
        val login = "https://portal.example.edu/login?mode=student"
        assertEquals(timetable, ShiguangNavigationUrls.startUrl(binding, login))
        assertEquals(login, ShiguangNavigationUrls.startUrl(null, login))
        assertEquals(timetable, ShiguangNavigationUrls.startUrl(binding, "$login&service="))
    }

    @Test
    fun `旧版绑定继续读取完整登录链接无需新增字段`() {
        val json = """{"schoolId":"school","schoolName":"测试学校","adapterId":"adapter","adapterName":"测试适配",
            "scriptPath":"test.js","loginUrl":"$callback","pageUrl":"$timetable","scheduleId":1}"""
        val old = Gson().fromJson(json, ShiguangSessionBinding::class.java)
        assertEquals(callback, ShiguangNavigationUrls.startUrl(old, old.loginUrl))
        assertNull(old.credentials)
    }

    @Test
    fun `课表定位保留学期参数和片段且接受认证签发的新票据`() {
        val target = binding.copy(pageUrl = "https://portal.example.edu/app?term=autumn&ticket=ST-old#/timetable")
        assertTrue(ShiguangNavigationUrls.isTimetable(target,
            "https://portal.example.edu/app?term=autumn&ticket=ST-new#/timetable"))
        assertFalse(ShiguangNavigationUrls.isTimetable(target, "https://portal.example.edu/app?term=spring#/timetable"))
        assertFalse(ShiguangNavigationUrls.isTimetable(target, "https://portal.example.edu/app?term=autumn#/home"))
        assertFalse(ShiguangNavigationUrls.isTimetable(target, "https://sso.example.edu/app?term=autumn#/timetable"))
    }

    @Test
    fun `课表定位忽略路径中的jsessionid并在清理地址时移除一次性ticket和jsessionid`() {
        val target = binding.copy(pageUrl = "https://jwxt.example.edu/jwglxt/kbcx/xskbcx.html?gnmkdm=N2151&layout=default")
        assertTrue(
            ShiguangNavigationUrls.isTimetable(
                target,
                "https://jwxt.example.edu/jwglxt/kbcx/xskbcx.html;jsessionid=A1B2C3D4?gnmkdm=N2151&layout=default&ticket=ST-999"
            )
        )
        assertEquals(
            "https://jwxt.example.edu/jwglxt/kbcx/xskbcx.html?gnmkdm=N2151&layout=default#/week/3",
            ShiguangNavigationUrls.cleanPageUrl(
                "https://jwxt.example.edu/jwglxt/kbcx/xskbcx.html;jsessionid=A1B2C3D4?gnmkdm=N2151&ticket=ST-999&layout=default#/week/3"
            )
        )
        val login = "https://portal.example.edu/login?mode=student"
        val dirtyBinding = binding.copy(
            pageUrl = "https://jwxt.example.edu/kbcx.html;jsessionid=OLD?gnmkdm=N2151&ticket=ST-OLD"
        )
        assertEquals(
            "https://jwxt.example.edu/kbcx.html?gnmkdm=N2151",
            ShiguangNavigationUrls.startUrl(dirtyBinding, login)
        )
    }

    @Test
    fun `保留路径内学期和菜单参数且不同学期不能视为同一课表`() {
        val url = "https://portal.example.edu/a;JSESSIONID=old;term=1/b;menu=42;jsessionid=tmp?TiCkEt=one&campus=2#week"
        val target = "https://portal.example.edu/a;term=1/b;menu=42?campus=2#week"
        assertEquals(target, ShiguangNavigationUrls.cleanPageUrl(url))
        assertTrue(ShiguangNavigationUrls.isTimetable(binding.copy(pageUrl = url), target))
        assertFalse(ShiguangNavigationUrls.isTimetable(binding.copy(pageUrl = url), target.replace("term=1", "term=2")))
    }

    @Test
    fun `课表从http升级到https时仍视为同一个返回目标`() {
        val target = binding.copy(pageUrl = "http://portal.example.edu/timetable?term=autumn")
        assertTrue(ShiguangNavigationUrls.isTimetable(target, "https://portal.example.edu/timetable?term=autumn"))
        assertFalse(ShiguangNavigationUrls.isTimetable(target, "http://portal.example.edu/timetable?term=autumn".replace("portal", "other")))
    }

    @Test
    fun `仅对同源HTTPS登录页自动提交已保存凭据`() {
        assertTrue(ShiguangNavigationUrls.canSubmitCredentials(
            "https://auth.example.edu/cas/login?service=%2Fhome",
            "https://auth.example.edu/cas/login?service=%2Fhome"
        ))
        assertFalse(ShiguangNavigationUrls.canSubmitCredentials(
            "http://auth.example.edu/login", "http://auth.example.edu/login"
        ))
        assertFalse(ShiguangNavigationUrls.canSubmitCredentials(
            "https://auth.example.edu/login", "http://auth.example.edu/login"
        ))
        assertFalse(ShiguangNavigationUrls.canSubmitCredentials(
            "https://auth.example.edu/login", "https://other.example.edu/login"
        ))
        assertFalse(ShiguangNavigationUrls.canSubmitCredentials(
            "https://auth.example.edu/login", "https://auth.example.edu:8443/login"
        ))
        assertFalse(ShiguangNavigationUrls.canSubmitCredentials(
            "not a URL", "https://auth.example.edu/login"
        ))
    }

    @Test
    fun `索引解析保留学校提供的回调地址所有参数`() {
        fun message(block: CodedOutputStream.() -> Unit): ByteArray = ByteArrayOutputStream().let { output ->
            CodedOutputStream.newInstance(output).apply { block(); flush() }
            output.toByteArray()
        }
        val adapter = message {
            writeString(1, "adapter"); writeString(2, "测试适配"); writeEnum(3, 2)
            writeString(4, "adapter.js"); writeString(5, callback)
        }
        val school = message {
            writeString(1, "school"); writeString(2, "测试学校"); writeString(4, "school"); writeByteArray(5, adapter)
        }
        val index = message {
            writeInt32(1, 2); writeString(2, "TIME_20261211000000_001"); writeByteArray(3, school)
        }
        assertEquals(callback, WarehouseIndex.decode(index).schools.single().adapters.single().loginUrl)
    }

    @Test
    fun `随包CQEPC适配实际使用当前上游直达课表回调入口`() {
        val index = WarehouseIndex.decode(File("src/main/assets/shiguang/school_index.pb").readBytes())
        val school = index.schools.single { it.id == "CQEPC" }
        assertEquals("重庆电力高等专科学校", school.name)
        val adapter = school.adapters.single { it.id == "CQEPC" }
        assertEquals(callback, adapter.loginUrl)
        assertEquals("resources/CQEPC/cqepc.js", adapter.scriptPath)
        assertEquals(callback, ShiguangNavigationUrls.startUrl(binding, adapter.loginUrl))
    }
}
