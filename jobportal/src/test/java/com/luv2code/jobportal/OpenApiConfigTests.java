package com.luv2code.jobportal;

import com.luv2code.jobportal.config.OpenApiConfig;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class OpenApiConfigTests {

    @Test
    void openApiConfigurationContainsApplicationMetadata() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI openAPI = config.jobPortalOpenAPI("8080", "");

        assertEquals("Job Portal API", openAPI.getInfo().getTitle());
        assertEquals("0.0.1-SNAPSHOT", openAPI.getInfo().getVersion());
        assertEquals("http://localhost:8080", openAPI.getServers().get(0).getUrl());
        assertNotNull(openAPI);
    }

    @Test
    void mvcCustomizerDocumentsControllerAndAuthenticationOperations() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI openAPI = config.jobPortalOpenAPI("8080", "");
        openAPI.setPaths(new Paths());

        config.jobPortalMvcCustomizer().customise(openAPI);

        assertEquals(24, openAPI.getPaths().size());
        assertNotNull(openAPI.getPaths().get("/login").getPost());
        assertNotNull(openAPI.getPaths().get("/logout").getPost());
        assertNotNull(openAPI.getPaths().get("/job-seeker-profile/downloadResume").getGet());
        assertEquals(10, openAPI.getTags().size());
    }

    @Test
    void applicationHistoryOperationDocumentsAuthenticationAndResponses() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI openAPI = config.jobPortalOpenAPI("8080", "");
        openAPI.setPaths(new Paths());

        config.jobPortalMvcCustomizer().customise(openAPI);

        io.swagger.v3.oas.models.Operation operation =
                openAPI.getPaths().get("/applications/").getGet();

        assertNotNull(operation);
        assertEquals("Application history", operation.getSummary());
        assertEquals(true, operation.getSecurity().stream()
                .anyMatch(requirement -> requirement.containsKey("sessionCookie")));
        assertNotNull(operation.getResponses().get("200"));
        assertNotNull(operation.getResponses().get("302"));
        assertNotNull(operation.getResponses().get("403"));
    }
}
