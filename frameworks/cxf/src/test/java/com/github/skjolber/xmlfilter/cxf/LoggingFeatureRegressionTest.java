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

import com.github.skjolber.xmlfilter.XmlFilter;
import com.github.skjolber.xmlfilter.core.MaxSizeXmlFilter;
import com.github.skjolber.xmlfilter.core.SingleXPathAnonymizeXmlFilter;

public class LoggingFeatureRegressionTest {

	private static final String XML = "<a><b>SECRET</b><c>v</c></a>";

	private final TestEventSender sender = new TestEventSender();
	private LoggingFeature feature = new LoggingFeature(sender);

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

	private String writer() throws Exception {
		Message message = message();
		message.setContent(Writer.class, new OutputStreamWriter(new ByteArrayOutputStream(), StandardCharsets.UTF_8));
		handle(provider().getOutInterceptors(), message);
		Writer writer = message.getContent(Writer.class);
		for(char c : XML.toCharArray()) {
			writer.write(c);
		}
		writer.close();
		return payload();
	}

	private boolean truncated() {
		return sender.getEvents().get(0).isTruncated();
	}

	@Test
	public void limitedPayloadIsFiltered() throws Exception {
		XmlFilter filter = new SingleXPathAnonymizeXmlFilter(true, "/a/b");
		// all possible limits, including within the sensitive value 
		for(int limit = 1; limit <= XML.length() + 1; limit++) {
			String limited = new MaxSizeXmlFilter(limit).process(XML);
			String expected = limited != null ? filter.process(limited) : AbstractLoggingInterceptor.CONTENT_SUPPRESSED;
			assertFalse(expected.contains("SE"));
			
			for(int memory : new int[]{-1, 5, 1000}) {
				for(int k = 0; k < 3; k++) {
					sender.getEvents().clear();
					feature = new LoggingFeature(sender);
					feature.setAnonymizeFilters("/a/b");
					feature.setDiscThreshold(limit);
					feature.setInMemThreshold(memory);
					
					assertEquals(expected, k == 0 ? in() : k == 1 ? out() : writer(), k + " " + limit + " " + memory);
					assertEquals(limit < XML.length(), truncated());
				}
			}
		}
	}

	@Test
	public void payloadLimitedByMemoryThresholdIsFiltered() throws Exception {
		feature.setAnonymizeFilters("/a/b");
		feature.setInMemThreshold(9);
		assertEquals("<a><b>[*****]<!-- [TRUNCATED] --></b></a>", in());
		assertTrue(truncated());
	}

	@Test
	public void limitedPayloadIsPruned() throws Exception {
		feature.setPruneFilters("/a/b");
		feature.setDiscThreshold(9);
		assertEquals("<a><b><!-- [SUBTREE REMOVED] --></b></a>", out());
	}

	@Test
	public void filterAddedAfterInitialization() throws Exception {
		provider();
		feature.setAnonymizeFilters("/a/b");
		feature.setDiscThreshold(20);
		assertEquals("<a><b>[*****]</b><c>v<!-- [TRUNCATED] --></c></a>", in());
	}

	@Test
	public void contentTypeSetWhileWriting() throws Exception {
		feature.setAnonymizeFilters("/a/b");
		feature.setDiscThreshold(20);
		for(String contentType : new String[]{"text/xml", "text/plain"}) {
			sender.getEvents().clear();
			Message message = message();
			message.remove(Message.CONTENT_TYPE);
			message.setContent(OutputStream.class, new ByteArrayOutputStream());
			handle(provider().getOutInterceptors(), message);
			message.put(Message.CONTENT_TYPE, contentType);
			OutputStream out = message.getContent(OutputStream.class);
			String content = contentType.equals("text/xml") ? XML : "a long line of plain text";
			out.write(content.getBytes(StandardCharsets.UTF_8));
			out.close();
			assertEquals(contentType.equals("text/xml") ? "<a><b>[*****]</b><c>v<!-- [TRUNCATED] --></c></a>" : content.substring(0, 20), payload());
			assertTrue(truncated());
		}
	}

	@Test
	public void outWithoutLimit() throws Exception {
		assertEquals(XML, out());
		assertFalse(truncated());
	}

	@Test
	public void writerWithoutLimit() throws Exception {
		assertEquals(XML, writer());
		assertFalse(truncated());
	}

	@Test
	public void suppressedMessageIsNotCut() throws Exception {
		feature.setAnonymizeFilters("/a/b");
		feature.setDiscThreshold(2);
		assertEquals(AbstractLoggingInterceptor.CONTENT_SUPPRESSED, in());
	}

	@Test
	public void malformedPayloadIsSuppressedIfSensitive() throws Exception {
		feature.setAnonymizeFilters("/a/b");
		assertEquals(AbstractLoggingInterceptor.CONTENT_SUPPRESSED, in("<a><b>SECRET</b></a></a>"));
	}

	@Test
	public void limitedPayloadIsWellformedIfNotSensitive() throws Exception {
		feature.setDiscThreshold(19);
		assertEquals("<a><b>SECRET</b><c><!-- [TRUNCATED] --></c></a>", in());
	}

	@Test
	public void memoryThresholdAboveDiscThreshold() throws Exception {
		feature.setDiscThreshold(20);
		feature.setInMemThreshold(1000);
		assertEquals("<a><b>SECRET</b><c>v<!-- [TRUNCATED] --></c></a>", in());
		assertTrue(truncated());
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
