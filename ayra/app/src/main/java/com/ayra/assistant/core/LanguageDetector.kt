package com.ayra.assistant.core
enum class UserLanguage { BENGALI, ENGLISH, BANGLISH, MIXED }
object LanguageDetector {
    private val bengaliRange = '\u0980'..'\u09FF'
    fun detect(text: String): UserLanguage {
        val bengaliChars = text.count { it in bengaliRange }
        val latinLetters = text.count { it in 'a'..'z' || it in 'A'..'Z' }
        val hasBengali = bengaliChars > 0
        val hasLatin = latinLetters > 0
        return when {
            hasBengali && hasLatin -> UserLanguage.MIXED
            hasBengali -> UserLanguage.BENGALI
            hasLatin -> {
                // Banglish heuristic: Latin-script message containing common Banglish words.
                val lower = text.lowercase()
                val banglishMarkers = listOf("ami","tumi","apni","kemon","acho","achen","korbo","korchi","korte","hobe","na","ki","ekta","amar","tomar","bhalo","ajke","kalke","kothay","kivabe","dhonnobad","please na")
                if (banglishMarkers.any { lower.contains(Regex("\\b$it\\b")) }) UserLanguage.BANGLISH else UserLanguage.ENGLISH
            }
            else -> UserLanguage.ENGLISH
        }
    }
    fun replyInstruction(lang: UserLanguage): String = when (lang) {
        UserLanguage.BENGALI -> "Reply in Bengali script (Bangla), naturally and clearly."
        UserLanguage.ENGLISH -> "Reply in English."
        UserLanguage.BANGLISH -> "Reply in Banglish: Bengali meaning written in Latin characters, exactly the style the user used. Do not switch to Bengali script."
        UserLanguage.MIXED -> "Reply in the same natural Bengali-English mix the user used, keeping each part in the script the user used for it."
    }
}
