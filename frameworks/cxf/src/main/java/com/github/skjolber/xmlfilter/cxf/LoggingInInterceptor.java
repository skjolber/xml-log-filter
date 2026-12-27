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
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.apache.cxf.common.injection.NoJSR250Annotations;
import org.apache.cxf.ext.logging.event.LogEvent;
import org.apache.cxf.ext.logging.event.LogEventSender;
import org.apache.cxf.ext.logging.slf4j.Slf4jEventSender;
import org.apache.cxf.interceptor.Fault;
import org.apache.cxf.io.CachedOutputStream;
import org.apache.cxf.io.CachedWriter;
import org.apache.cxf.message.Message;
import org.apache.cxf.phase.Phase;

import com.github.skjolber.xmlfilter.XmlFilter;

/**
 * 
 */
@NoJSR250Annotations
public class LoggingInInterceptor extends AbstractLoggingEventInterceptor {

	private Set<String> sensitiveProtocolHeaders = new HashSet<>();
	
    public LoggingInInterceptor() {
    	this(new Slf4jEventSender());
    }

    public LoggingInInterceptor(LogEventSender sender) {
        super(Phase.PRE_INVOKE, sender);
    }
    
    public void setSensitiveProtocolHeaders(Set<String> sensitiveProtocolHeaders) {
		this.sensitiveProtocolHeaders = sensitiveProtocolHeaders;
	}

    public void handleMessage(Message message) throws Fault {
        createExchangeId(message);
        final LogEvent event = logEventMapper.map(message, sensitiveProtocolHeaders);
        if (shouldLogContent(event)) {
            addContent(message, event);
        } else {
            event.setPayload(AbstractLoggingInterceptor.CONTENT_SUPPRESSED);
        }
        logEventSender.send(event);
        
    }

    private int getMaxPayloadSize() {
    	// see LoggingAccumulatorInteceptor
    	if(discThreshold > 0) {
    		return discThreshold;
    	}
    	return memThreshold > 0 ? memThreshold : -1;
    }

    private void addContent(Message message, final LogEvent event) {
        try {
            CachedOutputStream cos = message.getContent(CachedOutputStream.class);
            
            if (cos != null) {
                handleOutputStream(event, message, cos);
            } else {
                CachedWriter writer = message.getContent(CachedWriter.class);
                if (writer != null) {
                    handleWriter(event, message, writer);
                } else {
                }
            }
        } catch (IOException e) {
            throw new Fault(e);
        }
    }

    private void handleOutputStream(final LogEvent event, Message message, CachedOutputStream cos) throws IOException {
        event.setFullContentFile(cos.getTempFile());
        
        int limit = getMaxPayloadSize();
        if(message.containsKey(LoggingAccumulatorInteceptor.TRUNCATED) || limit != -1 && cos.size() > limit) {
            event.setTruncated(true);
        }

        String payload = readPayload(cos, (String)message.get(Message.ENCODING), limit);
        cos.close();

        filterPayload(event, payload);
    }

    private void handleWriter(final LogEvent event, Message message, CachedWriter writer) throws IOException {
        event.setFullContentFile(writer.getTempFile());
        
        int limit = getMaxPayloadSize();
        // there is at least one byte per character
        int maxLength = (int)(limit == -1 ? writer.size() : Math.min(limit, writer.size()));

        StringBuilder buffer = new StringBuilder(maxLength);
        writer.writeCacheTo(buffer, maxLength);
        if(buffer.length() > maxLength) {
            buffer.setLength(maxLength);
        }

        String payload = limitPayload(buffer.toString(), (String)message.get(Message.ENCODING), limit);
        if(writer.size() > payload.length()) {
            event.setTruncated(true);
        }
        
        filterPayload(event, payload);
    }

    public void setXmlFilter(XmlFilter xmlFilter) {
		this.xmlFilter = xmlFilter;
	}
}
