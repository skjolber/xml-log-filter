package com.github.skjolber.xml.prettyprint.jaxrs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Collectors;

import org.apache.cxf.jaxrs.client.WebClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.github.skjolber.xmlns.schema.logger.SampleRestApplication;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * Class-level annotation, for requests without a body.
 */

@SpringBootTest(classes = SampleRestApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
public class TestClassFilterResponse {

	@LocalServerPort
	private int port;

	private final Logger logger = (Logger) LoggerFactory.getLogger(XmlLogContainerFilter.class);
	private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

	@BeforeEach
	public void attach() {
		appender.start();
		logger.addAppender(appender);
	}

	@AfterEach
	public void detach() {
		logger.detachAppender(appender);
	}

	private int get(String path) {
		return WebClient.create("http://localhost:" + port + "/services/logger2").path(path).accept("application/xml").get().getStatus();
	}

	private String log() {
		return appender.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.joining("\n"));
	}

	@Test
	public void responseIsAnonymized() {
		assertEquals(200, get("secret"));
		assertTrue(log().contains("<a><address>[*****]</address></a>"), log());
		assertFalse(log().contains("SECRET"), log());
	}

	@Test
	public void malformedResponseIsSuppressed() {
		assertEquals(200, get("malformed"));
		assertTrue(log().contains(XmlLogContainerFilter.CONTENT_SUPPRESSED), log());
		assertFalse(log().contains("SECRET"), log());
	}

	@Test
	public void incompleteResponseIsAnonymized() {
		assertEquals(200, get("incomplete"));
		assertTrue(log().contains("<a><address>[*****]</address><b>x</b><address>[*****]"), log());
		assertFalse(log().contains("SEC"), log());
	}

	@Test
	public void requestIsLoggedWithoutPadding() {
		assertEquals(200, WebClient.create("http://localhost:" + port + "/services/logger2").path("post").type("application/xml").accept("application/xml").post("<a><address>SECRET</address></a>").getStatus());
		assertTrue(log().contains("<a><address>[*****]</address></a>"), log());
		assertEquals(-1, log().indexOf('\0'));
	}

	@Test
	public void numericContentLength() {
		assertEquals(200, get("contentLength"));
	}
}
