/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package com.github.skjolber.xmlfilter.cxf;

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.apache.cxf.common.util.StringUtils;
import org.apache.cxf.ext.logging.event.LogEvent;
import org.apache.cxf.io.CachedOutputStream;
import org.apache.cxf.message.Message;
import org.apache.cxf.phase.AbstractPhaseInterceptor;

public abstract class AbstractLoggingInterceptor extends AbstractPhaseInterceptor<Message> {
	
    private static final Set<String> BINARY_CONTENT_MEDIA_TYPES;
    static {
        BINARY_CONTENT_MEDIA_TYPES = new HashSet<String>();
        BINARY_CONTENT_MEDIA_TYPES.add("application/octet-stream");
        BINARY_CONTENT_MEDIA_TYPES.add("image/png");
        BINARY_CONTENT_MEDIA_TYPES.add("image/jpeg");
        BINARY_CONTENT_MEDIA_TYPES.add("image/gif");
    }
    private static final String MULTIPART_CONTENT_MEDIA_TYPE = "multipart";
    protected static final String CONTENT_SUPPRESSED = "--- Content suppressed ---";
    
    public static boolean isBinaryContent(Message message) {
        String contentType = safeGet(message, Message.CONTENT_TYPE);
        return contentType != null && BINARY_CONTENT_MEDIA_TYPES.contains(contentType);
    }
    
    public static boolean isMultipartContent(Message message) {
        String contentType = safeGet(message, Message.CONTENT_TYPE);
        return contentType != null && contentType.startsWith(MULTIPART_CONTENT_MEDIA_TYPE);
    }

    private static String safeGet(Message message, String key) {
        if (!message.containsKey(key)) {
            return null;
        }
        Object value = message.get(key);
        return (value instanceof String) ? value.toString() : null;
    }

    protected int logThreshold = -1; // maximum payload logged (after filtering, in characters)
    protected int discThreshold = -1; // maximum payload held on disc (before filtering, in bytes)
    protected int memThreshold = -1; // maximum payload held in memory (before filtering, in bytes)
    
    protected boolean logBinary;
    protected boolean logMultipart = true;

    public AbstractLoggingInterceptor(String phase) {
        super(phase);
    }

    public void setInMemThreshold(int t) {
        this.memThreshold = t;
    }

    public int getInMemThreshold() {
        return memThreshold;
    }

    /**
     * Read the first part of the cached content. The limit is applied before decoding, 
     * so the result does not depend on whether the content is held in memory or on disc. 
     * 
     * @param cos cached content
     * @param encoding character encoding, or null for UTF-8
     * @param limit max number of bytes, or -1 if no limit
     * @return decoded content, without any partial character at the limit
     * @throws IOException if content cannot be read
     */

    protected static String readPayload(CachedOutputStream cos, String encoding, int limit) throws IOException {
        Charset charset;
        try {
            charset = StringUtils.isEmpty(encoding) ? StandardCharsets.UTF_8 : Charset.forName(encoding);
        } catch(IllegalArgumentException e) {
            throw new UnsupportedEncodingException(encoding);
        }

        byte[] bytes;
        try (InputStream in = cos.getInputStream()) {
            bytes = in.readNBytes(limit == -1 ? Integer.MAX_VALUE : limit);
        }
        if(limit == -1 || bytes.length < limit) {
            return new String(bytes, charset);
        }

        CharsetDecoder decoder = charset.newDecoder()
        		.onMalformedInput(CodingErrorAction.REPLACE)
        		.onUnmappableCharacter(CodingErrorAction.REPLACE);
        CharBuffer chars = CharBuffer.allocate((int)Math.ceil(bytes.length * (double)decoder.maxCharsPerByte()));
        decoder.decode(ByteBuffer.wrap(bytes), chars, false);
        return chars.flip().toString();
    }

    /**
     * Limit characters by their encoded size, so that the result is the same as for {@linkplain #readPayload(CachedOutputStream, String, int)}. 
     * 
     * @param payload characters
     * @param encoding character encoding, UTF-8 is assumed if null or not supported
     * @param limit max number of bytes, or -1 if no limit
     * @return the characters which fit within the limit
     */

    protected static String limitPayload(String payload, String encoding, int limit) {
        if(limit == -1) {
            return payload;
        }
        CharsetEncoder encoder = newEncoder(encoding)
        		.onMalformedInput(CodingErrorAction.REPLACE)
        		.onUnmappableCharacter(CodingErrorAction.REPLACE);

        long maxSize = (long)Math.ceil(payload.length() * (double)encoder.maxBytesPerChar());
        CharBuffer chars = CharBuffer.wrap(payload);
        encoder.encode(chars, ByteBuffer.allocate((int)Math.min(limit, maxSize)), false);
        return payload.substring(0, chars.position());
    }

    private static CharsetEncoder newEncoder(String encoding) {
        // the encoding is only used for the size, so do not fail the message
        try {
            if(!StringUtils.isEmpty(encoding)) {
                return Charset.forName(encoding).newEncoder();
            }
        } catch(IllegalArgumentException | UnsupportedOperationException e) {
            // ignore
        }
        return StandardCharsets.UTF_8.newEncoder();
    }

    protected boolean shouldLogContent(Message message) {
    	return shouldLogContent(isBinaryContent(message), isMultipartContent(message));
    }
    
    protected boolean shouldLogContent(LogEvent event) {
    	return shouldLogContent(event.isBinaryContent(), event.isMultipartContent());
    }

    protected boolean shouldLogContent(boolean binaryContent, boolean multipartContent) {
        return binaryContent && logBinary 
            || multipartContent && logMultipart
            || !binaryContent && !multipartContent;
    }

    public void setLogBinary(boolean logBinary) {
        this.logBinary = logBinary;
    }
    
    public void setLogMultipart(boolean logMultipart) {
        this.logMultipart = logMultipart;
    }

    public void setDiscThreshold(int discThreshold) {
		this.discThreshold = discThreshold;
	}
    
    public void setLogThreshold(int logThreshold) {
		this.logThreshold = logThreshold;
	}
    
    public int getMemThreshold() {
		return memThreshold;
	}
    
    public int getLogThreshold() {
		return logThreshold;
	}

}
