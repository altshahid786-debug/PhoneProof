package com.phoneproof.agent;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AgentPayloadBuilderTest {

    @Test
    public void normalizesControllerUrlsToSubmitEndpoint() {
        assertEquals("http://192.168.43.1:8765/t/abcd/submit",
                AgentPayloadBuilder.normalizeSubmitUrl("192.168.43.1:8765/t/abcd"));
        assertEquals("http://192.168.1.25:8765/t/abcd/submit",
                AgentPayloadBuilder.normalizeSubmitUrl("http://192.168.1.25:8765/t/abcd/"));
        assertEquals("http://192.168.1.25:8765/t/abcd/submit",
                AgentPayloadBuilder.normalizeSubmitUrl("http://192.168.1.25:8765/t/abcd/submit"));
    }

    @Test
    public void allowsOnlyPrivateLanAndLoopbackHosts() {
        assertTrue(AgentPayloadBuilder.isAllowedLocalHost("http://192.168.43.1:8765/t/1234/submit"));
        assertTrue(AgentPayloadBuilder.isAllowedLocalHost("http://10.0.0.5:8765/t/1234/submit"));
        assertTrue(AgentPayloadBuilder.isAllowedLocalHost("http://172.20.10.1:8765/t/1234/submit"));
        assertTrue(AgentPayloadBuilder.isAllowedLocalHost("http://127.0.0.1:8765/t/1234/submit"));
        assertTrue(AgentPayloadBuilder.isAllowedLocalHost("http://localhost:8765/t/1234/submit"));

        assertFalse(AgentPayloadBuilder.isAllowedLocalHost("https://example.com/submit"));
        assertFalse(AgentPayloadBuilder.isAllowedLocalHost("http://8.8.8.8:8765/t/1234/submit"));
        assertFalse(AgentPayloadBuilder.isAllowedLocalHost("http://172.32.0.1:8765/t/1234/submit"));
        assertFalse(AgentPayloadBuilder.isAllowedLocalHost("ftp://192.168.1.1/submit"));
    }
}
