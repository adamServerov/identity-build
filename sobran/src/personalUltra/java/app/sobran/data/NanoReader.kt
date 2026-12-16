package app.sobran.data

import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.common.FeatureStatus

class NanoReader : LocalReader {
    override suspend fun suggest(prompt: String): String? {
        val model = Generation.getClient()
        return try {
            if (model.checkStatus() != FeatureStatus.AVAILABLE) null
            else model.generateContent(prompt).candidates.firstOrNull()?.text
        } finally { model.close() }
    }
}
