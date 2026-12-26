package com.github.skjolber.xmlns.schema.logger;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Response;

import com.github.skjolber.xml.prettyprint.jaxrs.XmlLogFilter;

@Path("logger2")
@XmlLogFilter(anonymizeFilters = {"/*/address"})
public class LoggerResource2 {

	@Produces("application/xml")
	@Consumes("application/xml")
    @Path("performLogMessageObject")
    @POST
    public PerformLogMessageResponse performLogMessageObject(PerformLogMessageRequest r) {
    	
    	PerformLogMessageResponse response = new PerformLogMessageResponse();
    	response.setStatus(1);
    	
        return response;
    }

	@Produces("application/xml")
    @Path("secret")
    @GET
    public String secret() {
        return "<a><address>SECRET</address></a>";
    }

	@Produces("application/xml")
    @Path("malformed")
    @GET
    public String malformed() {
        return "<a><address>SECRET</address></a></a>";
    }

	@Produces("application/xml")
    @Path("incomplete")
    @GET
    public String incomplete() {
        return "<a><address>SECRET</address><b>x</b><address>SEC";
    }

	@Produces("application/xml")
	@Consumes("application/xml")
    @Path("post")
    @POST
    public String post(String xml) {
        return "<a/>";
    }

	@Produces("application/xml")
    @Path("contentLength")
    @GET
    public Response contentLength() {
        return Response.ok("<a/>").header("Content-Length", 4).build();
    }

}
