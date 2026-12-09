package app.dream2gether.core.llm

import app.dream2gether.core.model.Segment

/** Local speech-to-text: whisper.cpp on the Mac, Pi and Android. */
interface SpeechToText {
    /** Recorded in night notes, e.g. `ggml-large-v3-turbo`. */
    val name: String

    /**
     * Transcribes a 16 kHz mono WAV file. [hint] is a short text with names and places, so the
     * model spells them the way the couple does.
     */
    fun transcribe(wavPath: String, language: String, hint: String?): List<Segment>
}
