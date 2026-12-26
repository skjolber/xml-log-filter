package com.github.skjolber.xmlfilter.cxf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.apache.cxf.ext.logging.event.LogEvent;
import org.apache.cxf.interceptor.AbstractBasicInterceptorProvider;
import org.apache.cxf.interceptor.Interceptor;
import org.apache.cxf.message.ExchangeImpl;
import org.apache.cxf.message.Message;
import org.apache.cxf.message.MessageImpl;
import org.junit.jupiter.api.Test;

public class LoggingFeatureRegressionTest {

	private static final String XML = "<a><b>SECRET</b><c>v</c></a>";

	private final TestEventSender sender = new TestEventSender();
	private final LoggingFeature feature = new LoggingFeature(sender);

	private static Message message() {
		Message message = new MessageImpl();
		message.setExchange(new ExchangeImpl());
		message.put(Message.CONTENT_TYPE, "text/xml");
		Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		headers.put("Authorization", Collections.singletonList("Bearer SECRET"));
		message.put(Message.PROTOCOL_HEADERS, headers);
		return message;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static void handle(List<Interceptor<? extends Message>> interceptors, Message message) {
		for(Interceptor interceptor : interceptors) {
			interceptor.handleMessage(message);
		}
	}

	private AbstractBasicInterceptorProvider provider() {
		AbstractBasicInterceptorProvider provider = new AbstractBasicInterceptorProvider() {};
		feature.initializeProvider(provider, null);
		return provider;
	}

	private String in() throws Exception {
		return in(XML);
	}

	private String in(String xml) throws Exception {
		Message message = message();
		message.setContent(InputStream.class, new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
		handle(provider().getInInterceptors(), message);
		// the application must get the whole message regardless of logging
		assertEquals(xml, new String(message.getContent(InputStream.class).readAllBytes(), StandardCharsets.UTF_8));
		return payload();
	}

	private String out() throws Exception {
		Message message = message();
		message.setContent(OutputStream.class, new ByteArrayOutputStream());
		handle(provider().getOutInterceptors(), message);
		OutputStream out = message.getContent(OutputStream.class);
		out.write(XML.getBytes(StandardCharsets.UTF_8));
		out.close();
		return payload();
	}

	private String payload() {
		assertEquals(1, sender.getEvents().size());
		return sender.getEvents().get(0).getPayload();
	}

	@Test
	public void truncatedPayloadIsAnonymized() throws Exception {
		feature.setAnonymizeFilters("/a/b");
		feature.setDiscThreshold(20);
		assertEquals("<a><b>[*****]</b><c>v", in());
		assertTrue(sender.getEvents().get(0).isTruncated());
	}

	@Test
	public void truncatedOutPayloadIsPruned() throws Exception {
		feature.setPruneFilters("/a/b");
		feature.setDiscThreshold(20);
		assertEquals("<a><b><!-- [SUBTREE REMOVED] --></b><c>v", out());
	}

	@Test
	public void payloadCutWithinSensitiveValueIsAnonymized() throws Exception {
		feature.setAnonymizeFilters("/a/b");
		feature.setDiscThreshold(9);
		assertEquals("<a><b>[*****]", in());
	}

	@Test
	public void malformedPayloadIsSuppressedIfSensitive() throws Exception {
		feature.setAnonymizeFilters("/a/b");
		assertEquals(AbstractLoggingInterceptor.CONTENT_SUPPRESSED, in("<a><b>SECRET</b></a></a>"));
	}

	@Test
	public void truncatedPayloadIsLoggedIfNotSensitive() throws Exception {
		feature.setDiscThreshold(20);
		assertEquals(XML.substring(0, 20), in());
	}

	@Test
	public void memoryThresholdAboveDiscThreshold() throws Exception {
		feature.setDiscThreshold(20);
		feature.setInMemThreshold(1000);
		assertEquals(XML.substring(0, 20), in());
	}

	@Test
	public void writerHidesSensitiveHeaders() throws Exception {
		feature.setSensitiveProtocolHeaders(Collections.singleton("Authorization"));
		Message message = message();
		message.setContent(Writer.class, new OutputStreamWriter(new ByteArrayOutputStream(), StandardCharsets.UTF_8));
		handle(provider().getOutInterceptors(), message);
		Writer writer = message.getContent(Writer.class);
		writer.write(XML);
		writer.close();
		payload();
		LogEvent event = sender.getEvents().get(0);
		assertFalse(event.getHeaders().toString().contains("SECRET"), event.getHeaders().toString());
	}
}
