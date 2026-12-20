package app.miinicio.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.speech.tts.TextToSpeech;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Spoken announcements in Spanish ("Se abrió YouTube Kids"). Uses the phone's own voice
 * engine and plays at notification volume, so the adult can hear it from nearby.
 */
final class Speaker implements TextToSpeech.OnInitListener {
    private final TextToSpeech tts;
    private final List<String> pending = new ArrayList<>();
    /** Last things said, newest last (also what tests read). */
    final ArrayDeque<String> history = new ArrayDeque<>();
    private boolean ready;
    private int counter;

    Speaker(Context c) {
        tts = new TextToSpeech(c.getApplicationContext(), this);
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) return;
        Locale device = Locale.getDefault();
        Locale spanish = "es".equals(device.getLanguage()) ? device : Locale.forLanguageTag("es-ES");
        if (tts.setLanguage(spanish) < 0) tts.setLanguage(Locale.forLanguageTag("es"));
        tts.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build());
        tts.setSpeechRate(0.95f);
        ready = true;
        for (String s : pending) speakNow(s);
        pending.clear();
    }

    void say(String text) {
        history.addLast(text);
        while (history.size() > 30) history.removeFirst();
        if (ready) speakNow(text);
        else if (pending.size() < 5) pending.add(text);
    }

    private void speakNow(String text) {
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, "mi-inicio-" + (counter++));
    }

    void shutdown() {
        tts.stop();
        tts.shutdown();
    }
}
