package com.nexuspay.destpsp.ipsclient;

import com.nexuspay.destpsp.iso20022.Direction;
import com.nexuspay.destpsp.iso20022.IsoXml;
import com.nexuspay.destpsp.iso20022.NexusMessage;
import com.nexuspay.destpsp.iso20022.ValidationResult;
import com.nexuspay.destpsp.iso20022.XsdValidator;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/nexus")
public class IpsMessagesController {
    private final DestinationIpsClient stub;
    private final DestinationIpsClient http;
    private final boolean mockDownstream;
    private final XsdValidator validator;

    public IpsMessagesController(@Qualifier("destinationIpsStub") DestinationIpsClient stub,
                                 @Qualifier("destinationIpsHttp") DestinationIpsClient http,
                                 @Value("${destination-psp.mock-downstream:false}") boolean mockDownstream,
                                 XsdValidator validator) {
        this.stub = stub;
        this.http = http;
        this.mockDownstream = mockDownstream;
        this.validator = validator;
    }

    @PostMapping(value = "/ips/deliver", consumes = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<byte[]> deliver(@RequestBody byte[] xml, HttpServletRequest request) {
        boolean testMode = "true".equalsIgnoreCase(request.getHeader("X-Test-Mode"));
        boolean demoMode = "true".equalsIgnoreCase(request.getHeader("X-Demo-Mode"));

        ValidationResult result = validator.validate(xml, Direction.INBOUND);
        if (!result.valid()) {
            return ResponseEntity.badRequest().build();
        }

        DestinationIpsClient.Response response;
        if (testMode || (!demoMode && mockDownstream)) {
            response = stub.deliver(xml, demoMode);
        } else {
            response = http.deliver(xml, demoMode);
        }
        return ResponseEntity.status(response.status())
                .header("X-Test-Mode", testMode ? "true" : "false")
                .header("X-Demo-Mode", demoMode ? "true" : "false")
                .contentType(MediaType.APPLICATION_XML)
                .body(response.body());
    }

    public static final String DEMO_MODE_HEADER = "X-Demo-Mode";
    public static final String TEST_MODE_HEADER = "X-Test-Mode";
}
