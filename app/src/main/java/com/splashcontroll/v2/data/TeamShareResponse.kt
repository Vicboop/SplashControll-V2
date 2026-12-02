package com.splashcontroll.v2.data

// Keep hosting errors distinct from the JSON errors returned by our own API.
internal fun teamShareResponseProblem(status: Int, contentType: String?, body: String, redirect: String? = null): String? {
    val hostingLogin = body.contains("_sites/dispatch-assets", ignoreCase = true) ||
        body.contains("signin-with-chatgpt", ignoreCase = true) ||
        redirect?.contains("signin-with-chatgpt", ignoreCase = true) == true
    if (hostingLogin) return "O portal ainda exige início de sessão no ChatGPT. O acesso por link com a palavra-passe do treinador ainda não está ativado."
    if (status == 403 && (body.contains("Error 1010", ignoreCase = true) || body.contains("error-1010", ignoreCase = true))) {
        return "O alojamento bloqueou a ligação ao portal (HTTP 403). Não é um erro na palavra-passe da equipa."
    }
    if (status in 300..399) return "O portal redirecionou a ligação e a app não conseguiu aceder à partilha (HTTP $status)."
    if (contentType?.contains("application/json", ignoreCase = true) != true) {
        return "O portal devolveu uma página em vez dos dados da partilha (HTTP $status)."
    }
    return null
}

