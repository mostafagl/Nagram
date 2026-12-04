package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import xyz.nextalone.nagram.network.NetworkLogRedaction;

/** Translation offer rules (English to Persian by default) and the network log redaction of message text. */
public class ParvaTranslateTest {

    @Test
    public void englishIsOfferedForPersianTarget() {
        assertTrue(ParvaTranslate.shouldOffer("Good morning, how are you?", "fa"));
        assertTrue(ParvaTranslate.shouldOffer("see https://example.com ok", "fa"));
        assertTrue(ParvaTranslate.shouldOffer("سلام the meeting is at 5 tomorrow", "fa")); // mostly English
    }

    @Test
    public void persianAndNonTextAreNotOfferedForPersianTarget() {
        assertFalse(ParvaTranslate.shouldOffer("سلام، حالت چطوره؟", "fa"));
        assertFalse(ParvaTranslate.shouldOffer("سلام عزیزم، فردا ساعت ۵ جلسه داریم ok", "fa")); // one short English word
        assertFalse(ParvaTranslate.shouldOffer("12345 !!! 😀", "fa"));
        assertFalse(ParvaTranslate.shouldOffer("", "fa"));
        assertFalse(ParvaTranslate.shouldOffer(null, "fa"));
        assertFalse(ParvaTranslate.shouldOffer("a", "fa"));
    }

    @Test
    public void otherTargets() {
        assertTrue(ParvaTranslate.shouldOffer("سلام دوست من", "en"));
        assertFalse(ParvaTranslate.shouldOffer("Hello my friend", "en"));
        assertTrue(ParvaTranslate.shouldOffer("Hello my friend", "ru"));
        assertFalse(ParvaTranslate.shouldOffer("Привет, друг", "ru"));
        assertTrue(ParvaTranslate.shouldOffer("Привет, друг", "fa-IR"));
        assertTrue(ParvaTranslate.shouldOffer("你好世界", "zh")); // unknown script: any text with letters
    }

    @Test
    public void effectiveTargetFollowsAppLanguageOnlyWhenUnset() {
        assertEquals("fa", ParvaTranslate.effectiveTarget("", "fa"));
        assertEquals("en", ParvaTranslate.effectiveTarget(null, "en"));
        assertEquals("fa", ParvaTranslate.effectiveTarget("fa", "en"));
    }

    @Test
    public void settingsChoicesAreFreeProvidersAndPersianFirst() {
        assertEquals(ParvaTranslate.DEFAULT_TARGET, ParvaTranslate.TARGETS[0]);
        assertEquals("fa", ParvaTranslate.DEFAULT_TARGET);
        // Translator.providerGoogle = 1, Translator.providerMicrosoft = 5: no key needed
        assertEquals(1, ParvaTranslate.PROVIDERS[0]);
        assertEquals(5, ParvaTranslate.PROVIDERS[1]);
    }

    @Test
    public void networkLogNeverKeepsMessageText() {
        final String google = "https://translate.google.com/translate_a/single?dj=1&q=secret%20text&sl=auto&tl=fa";
        assertTrue(NetworkLogRedaction.carriesMessageText(google));
        assertEquals("https://translate.google.com/translate_a/single", NetworkLogRedaction.stripQuery(google));
        assertFalse(NetworkLogRedaction.mayKeepResponse("GET", google, null));
        // LLM providers live at any address and post the text in the body
        assertFalse(NetworkLogRedaction.mayKeepResponse("POST", "https://llm.example.com/v1/chat/completions", "{\"messages\":[]}"));
        assertTrue(NetworkLogRedaction.carriesMessageText("https://edge.microsoft.com/translate/translatetext"));
        assertTrue(NetworkLogRedaction.carriesMessageText("https://api-free.deepl.com/v2/x"));
        assertTrue(NetworkLogRedaction.mayKeepResponse("GET", "https://example.com/artwork.json", null));
        assertEquals("https://a.b/c", NetworkLogRedaction.stripQuery("https://a.b/c#frag"));
        assertEquals(null, NetworkLogRedaction.stripQuery(null));
    }

    @Test
    public void networkLogErrorsDropQuotedUrls() {
        assertEquals("HttpRequestTimeoutException", NetworkLogRedaction.redactError("HttpRequestTimeoutException",
                "Request timeout has expired [url=https://translate.google.com/translate_a/single?q=secret, request_timeout=30000 ms]"));
        assertEquals("UnknownHostException: Unable to resolve host", NetworkLogRedaction.redactError("UnknownHostException", "Unable to resolve host"));
        assertEquals("IOException", NetworkLogRedaction.redactError("IOException", null));
    }
}
