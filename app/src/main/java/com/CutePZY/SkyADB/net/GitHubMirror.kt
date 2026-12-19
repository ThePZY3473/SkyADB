package com.CutePZY.SkyADB.net

/**
 * 把 GitHub 官方链接按用户配置的镜像站模板重写。
 *
 * 模板占位符：
 * - `{mirror}`：镜像站域名（用户填写，不带协议，如 github.cutepzy.dpdns.org）
 * - `{path}`：原链接中域名之后的路径（不带开头的 `/`）
 *
 * 默认模板：
 * - 普通链接：https://{mirror}/{path}（github.com）
 * - API 链接：https://{mirror}/api/{path}（api.github.com）
 *
 * 镜像站留空时原样返回官方链接；不内置任何镜像。
 */
object GitHubMirror {
    const val DefaultWebTemplate = "https://{mirror}/{path}"
    const val DefaultApiTemplate = "https://{mirror}/api/{path}"

    fun rewrite(
        url: String,
        mirror: String,
        webTemplate: String = DefaultWebTemplate,
        apiTemplate: String = DefaultApiTemplate,
    ): String {
        val mirrorHost = mirror.trim().trimEnd('/')
        if (mirrorHost.isEmpty()) return url
        val parsed = parseHostAndPath(url) ?: return url
        val template = when (parsed.first.lowercase()) {
            "github.com" -> webTemplate.ifBlank { DefaultWebTemplate }
            "api.github.com" -> apiTemplate.ifBlank { DefaultApiTemplate }
            else -> return url
        }
        val path = parsed.second.trimStart('/')
        val replaced = template
            .replace("{mirror}", mirrorHost)
            .replace("{path}", path)
        // 保留查询参数（如 releases/latest 后附带的参数）
        val queryIndex = url.indexOf('?')
        if (queryIndex >= 0 && !replaced.contains('?')) {
            return replaced + url.substring(queryIndex)
        }
        return replaced
    }

    /** 解析为 host 与 path（不含查询参数与协议）。 */
    private fun parseHostAndPath(url: String): Pair<String, String>? {
        val schemeIndex = url.indexOf("://")
        val start = if (schemeIndex >= 0) schemeIndex + 3 else 0
        val rest = url.substring(start)
        val hostEnd = rest.indexOf('/').let { if (it < 0) rest.length else it }
        val host = rest.substring(0, hostEnd)
        if (host.isEmpty()) return null
        val pathAndQuery = rest.substring(hostEnd)
        val path = pathAndQuery.substringBefore('?').substringBefore('#')
        return host to path.trimStart('/')
    }
}
