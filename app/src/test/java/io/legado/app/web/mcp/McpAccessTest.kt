package io.legado.app.web.mcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/**
 * MCP 访问白名单与端点地址的契约守卫。
 *
 * 守的边界：放行名单同时包含回环（localhost / 127.0.0.1 / ::1）与局域网地址；origin 由 host 按 http 推导；
 * 有 LAN 地址就用 LAN 地址，列表为空才回落回环；令牌请求头必须非空，不能退成无头访问。
 */
class McpAccessTest {

    @Test
    fun hostAndOriginAllowListsIncludeLoopbackAndLan() {
        val address = InetAddress.getByName("192.168.3.9")
        val hosts = McpAccess.allowedHosts(listOf(address, address))

        assertEquals(listOf("localhost", "127.0.0.1", "[::1]", "192.168.3.9"), hosts)
        assertEquals(
            listOf(
                "http://localhost",
                "http://127.0.0.1",
                "http://[::1]",
                "http://192.168.3.9",
            ),
            McpAccess.allowedOrigins(hosts),
        )
    }

    @Test
    fun endpointUsesLanAddressOrLoopbackFallback() {
        assertEquals(
            listOf("http://192.168.3.9:1236/mcp"),
            McpAccess.endpointUrls(listOf(InetAddress.getByName("192.168.3.9")), 1236),
        )
        assertEquals(
            listOf("http://127.0.0.1:1236/mcp"),
            McpAccess.endpointUrls(emptyList(), 1236),
        )
        assertTrue(McpAccess.TOKEN_HEADER.isNotBlank())
    }
}
