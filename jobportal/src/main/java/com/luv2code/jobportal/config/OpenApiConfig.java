package com.luv2code.jobportal.config;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

@Configuration
@SecurityScheme(
        name = "sessionCookie",
        type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE,
        paramName = "JSESSIONID",
        description = "Session-based authentication through the application's form login."
)
public class OpenApiConfig {

    @Bean
    public OpenAPI jobPortalOpenAPI(
            @Value("${server.port:8080}") String serverPort,
            @Value("${server.servlet.context-path:}") String contextPath
    ) {
        String url = "http://localhost:" + serverPort + contextPath;

        return new OpenAPI()
                .info(new Info()
                        .title("Job Portal API")
                        .description("OpenAPI documentation for the complete Job Portal application HTTP surface. "
                                        + "This application is primarily server-rendered with Thymeleaf: HTML pages and form redirects are documented "
                                        + "as navigation operations rather than JSON REST APIs.")
                        .version("0.0.1-SNAPSHOT"))
                .servers(List.of(new Server()
                        .url(url)
                        .description("Configured application server")));
    }

    @Bean
    public OpenApiCustomizer jobPortalMvcCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            openApi.getComponents().addSecuritySchemes(
                    "sessionCookie",
                    new io.swagger.v3.oas.models.security.SecurityScheme()
                            .type(io.swagger.v3.oas.models.security.SecurityScheme.Type.APIKEY)
                            .in(io.swagger.v3.oas.models.security.SecurityScheme.In.COOKIE)
                            .name("JSESSIONID")
                            .description("Session cookie created by Spring Security form login.")
            );
            openApi.getComponents().addSecuritySchemes(
                    "csrfToken",
                    new io.swagger.v3.oas.models.security.SecurityScheme()
                            .type(io.swagger.v3.oas.models.security.SecurityScheme.Type.APIKEY)
                            .in(io.swagger.v3.oas.models.security.SecurityScheme.In.HEADER)
                            .name("X-CSRF-TOKEN")
                            .description("CSRF token; Thymeleaf forms submit it as the _csrf form parameter.")
            );

            openApi.setTags(List.of(
                    new Tag().name("Authentication").description("Session login and logout"),
                    new Tag().name("Registration").description("Account registration"),
                    new Tag().name("Job Seeker").description("Candidate profile and candidate workflows"),
                    new Tag().name("Recruiter").description("Recruiter profile and recruiter workflows"),
                    new Tag().name("Job Management").description("Posting, editing and deleting jobs"),
                    new Tag().name("Job Search").description("Dashboard and public job search"),
                    new Tag().name("Job Applications").description("Job application workflows"),
                    new Tag().name("Saved Jobs").description("Saved job workflows"),
                    new Tag().name("File Downloads").description("Resume downloads"),
                    new Tag().name("Other").description("Application navigation pages")
            ));

            io.swagger.v3.oas.models.Paths paths = openApi.getPaths();
            if (paths == null) {
                paths = new io.swagger.v3.oas.models.Paths();
                openApi.setPaths(paths);
            }

            addPage(paths, "/",
                    "Home page",
                    "Renders the public Job Portal landing page.",
                    "Other",
                    null);
            addPage(paths, "/register",
                    "Registration page",
                    "Renders the account registration form.",
                    "Registration",
                    null);
            addPage(paths, "/login",
                    "Login page",
                    "Renders the Thymeleaf form-login page.",
                    "Authentication",
                    null);

            paths.put("/login", paths.get("/login") == null
                    ? new PathItem()
                    : paths.get("/login"));
            paths.get("/login").post(loginPost());

            paths.put("/logout", logoutPost());

            addHtmlPost(paths, "/register/new", "Register account",
                    "Creates a Job Seeker or Recruiter account and redirects to the dashboard.",
                    "Registration",
                    List.of(
                            formParam("email", "Account email", true),
                            formParam("password", "Plain-text password for account creation", true),
                            formParam("userTypeId", "Selected users_type identifier", true)
                    ),
                    false);

            addSearchPage(paths, "/dashboard/",
                    "Job dashboard",
                    "Renders role-specific dashboard results.",
                    true);
            addSearchPage(paths, "/global-search/",
                    "Global job search",
                    "Renders public job-search results.",
                    false);

            addHtmlPageWithSecurity(paths, "/dashboard/add", "New job page",
                    "Renders the recruiter job-posting form.", "Job Management",
                    "Recruiter");

            addHtmlPost(paths, "/dashboard/addNew", "Create job",
                    "Creates a job posted by the authenticated recruiter.",
                    "Job Management",
                    jobPostParameters(),
                    true);

            addHtmlPost(paths, "/dashboard/edit/{id}", "Open job edit form",
                    "Loads an existing job into the job-edit form.",
                    "Job Management",
                    List.of(pathParam("id", "Job post identifier")),
                    true);

            addHtmlPost(paths, "/dashboard/deleteJob/{id}", "Delete job",
                    "Deletes an owned job and associated applications/saved records.",
                    "Job Management",
                    List.of(pathParam("id", "Job post identifier")),
                    true);

            addHtmlPageWithSecurity(paths, "/job-details-apply/{id}", "Job details page",
                    "Renders job details and role-specific application/save controls.",
                    "Job Applications",
                    null);
            addParameterToExisting(paths, "/job-details-apply/{id}", "GET",
                    pathParam("id", "Job post identifier"));

            addHtmlPageWithSecurity(paths, "/applications/", "Application history",
                    "Renders the authenticated Job Seeker's submitted applications.",
                    "Job Applications",
                    "Job Seeker");

            addHtmlPost(paths, "/job-details/apply/{id}", "Apply for job",
                    "Creates an application for the authenticated Job Seeker.",
                    "Job Applications",
                    List.of(pathParam("id", "Job post identifier")),
                    true);

            addHtmlPost(paths, "/job-details/save/{id}", "Save job",
                    "Creates a saved-job record for the authenticated Job Seeker.",
                    "Saved Jobs",
                    List.of(pathParam("id", "Job post identifier")),
                    true);

            addHtmlPageWithSecurity(paths, "/saved-jobs/", "Saved jobs page",
                    "Renders jobs saved by the authenticated Job Seeker.",
                    "Saved Jobs",
                    "Job Seeker");

            addHtmlPageWithSecurity(paths, "/job-seeker-profile/", "Candidate profile page",
                    "Renders the authenticated candidate profile form.",
                    "Job Seeker",
                    "Job Seeker");

            addHtmlPost(paths, "/job-seeker-profile/addNew", "Update candidate profile",
                    "Updates candidate profile fields and optional image/resume uploads.",
                    "Job Seeker",
                    seekerProfileParameters(),
                    true);

            addHtmlPageWithSecurity(paths, "/job-seeker-profile/{id}", "Candidate profile by ID",
                    "Renders a candidate profile page.",
                    "Job Seeker",
                    null);
            addParameterToExisting(paths, "/job-seeker-profile/{id}", "GET",
                    pathParam("id", "Candidate user identifier"));

            privateCandidateFileOperation(paths);

            addHtmlPageWithSecurity(paths, "/recruiter-profile/", "Recruiter profile page",
                    "Renders the authenticated recruiter profile form.",
                    "Recruiter",
                    "Recruiter");

            addHtmlPost(paths, "/recruiter-profile/addNew", "Update recruiter profile",
                    "Updates recruiter profile fields and optional image upload.",
                    "Recruiter",
                    recruiterProfileParameters(),
                    true);

            recruiterPhotoOperation(paths);

            // Springdoc discovers the resume method; this ensures its path is complete.
            resumeOperation(paths);
        };
    }

    private Operation loginPost() {
        Operation operation = htmlPostOperation(
                "Login",
                "Authenticates with username and password and creates a JSESSIONID session.",
                "Authentication",
                List.of(formParam("username", "Account email", true),
                        formParam("password", "Account password", true)));
        operation.getResponses().addApiResponse("302",
                redirectResponse("Redirects to /dashboard/ on success or /login?error on failure."));
        operation.getResponses().addApiResponse("403",
                plainResponse("CSRF validation rejected the login request."));
        operation.addSecurityItem(new SecurityRequirement().addList("csrfToken"));
        return operation;
    }

    private PathItem logoutPost() {
        Operation operation = htmlPostOperation(
                "Logout",
                "Invalidates the current Spring Security session.",
                "Authentication",
                List.of());
        operation.getResponses().clear();
        operation.getResponses()
                .addApiResponse("302", redirectResponse("Redirects to /."));
        operation.getResponses()
                .addApiResponse("403", plainResponse("Missing or invalid CSRF token."));
        operation.addSecurityItem(new SecurityRequirement().addList("sessionCookie"));
        operation.addSecurityItem(new SecurityRequirement().addList("csrfToken"));
        return new PathItem().post(operation);
    }

    private void privateCandidateFileOperation(io.swagger.v3.oas.models.Paths paths) {
        PathItem item = new PathItem();
        Operation operation = new Operation()
                .addTagsItem("File Downloads")
                .summary("Download an authorized candidate private file")
                .description("Job Seekers may access their own file. Recruiters may access candidate files only after a related application.")
                .addParametersItem(pathParam("id", "Candidate user identifier"))
                .addParametersItem(queryParam("fileName", "Exact private file name"))
                .addSecurityItem(new SecurityRequirement().addList("sessionCookie"))
                .responses(new ApiResponses()
                        .addApiResponse("200", new ApiResponse().description("Private file")
                                .content(new Content().addMediaType("application/octet-stream",
                                        new MediaType().schema(new Schema<>().type("string").format("binary")))))
                        .addApiResponse("400", plainResponse("Invalid or traversal filename"))
                        .addApiResponse("403", plainResponse("User is not authorized"))
                        .addApiResponse("404", plainResponse("File not found"))
                        .addApiResponse("401", plainResponse("Authentication required")));
        item.setGet(operation);
        paths.put("/job-seeker-profile/file/{id}", item);
    }

    private void recruiterPhotoOperation(io.swagger.v3.oas.models.Paths paths) {
        PathItem item = new PathItem();
        Operation operation = new Operation()
                .addTagsItem("File Downloads")
                .summary("Download the authenticated recruiter profile photo")
                .addParametersItem(queryParam("fileName", "Exact profile photo file name"))
                .addSecurityItem(new SecurityRequirement().addList("sessionCookie"))
                .responses(new ApiResponses()
                        .addApiResponse("200", new ApiResponse().description("Recruiter profile photo")
                                .content(new Content().addMediaType("application/octet-stream",
                                        new MediaType().schema(new Schema<>().type("string").format("binary")))))
                        .addApiResponse("400", plainResponse("Invalid or traversal filename"))
                        .addApiResponse("404", plainResponse("Photo not found"))
                        .addApiResponse("401", plainResponse("Authentication required")));
        item.setGet(operation);
        paths.put("/recruiter-profile/photo", item);
    }

    private void resumeOperation(io.swagger.v3.oas.models.Paths paths) {
        PathItem item = paths.get("/job-seeker-profile/downloadResume");
        if (item == null) {
            item = new PathItem();
            paths.put("/job-seeker-profile/downloadResume", item);
        }
        item.setGet(new Operation()
                .addTagsItem("File Downloads")
                .summary("Download candidate resume")
                .description("Downloads a resume for an authorized Job Seeker or related Recruiter.")
                .addParametersItem(queryParam("fileName", "Resume filename"))
                .addParametersItem(queryParam("userID", "Candidate user identifier"))
                .addSecurityItem(new SecurityRequirement().addList("sessionCookie"))
                .responses(binaryResponses()));
    }

    private ApiResponses binaryResponses() {
        ApiResponses responses = new ApiResponses();
        responses.addApiResponse("200",
                new ApiResponse().description("Resume downloaded")
                        .content(new Content().addMediaType("application/octet-stream",
                                new MediaType().schema(new Schema<>().type("string").format("binary")))));
        responses.addApiResponse("400", plainResponse("Invalid user identifier or unreadable file."));
        responses.addApiResponse("403", plainResponse("Resume is not authorized for the authenticated role."));
        responses.addApiResponse("404", plainResponse("Resume file not found."));
        return responses;
    }

    private void addPage(io.swagger.v3.oas.models.Paths paths, String path, String summary,
                         String description, String tag, String role) {
        Operation operation = htmlGetOperation(summary, description, tag);
        operation.responses(htmlResponses());
        if (role != null) {
            operation.addSecurityItem(new SecurityRequirement().addList("sessionCookie"));
        }
        PathItem item = paths.get(path);
        if (item == null) {
            item = new PathItem();
            paths.put(path, item);
        }
        item.setGet(operation);
    }

    private void addHtmlPageWithSecurity(io.swagger.v3.oas.models.Paths paths, String path, String summary,
                                         String description, String tag, String role) {
        Operation operation = htmlGetOperation(summary, description, tag);
        operation.responses(htmlResponses());
        if (role != null) {
            operation.addSecurityItem(new SecurityRequirement().addList("sessionCookie"));
        } else if (!"/".equals(path) && !path.startsWith("/global-search")) {
            operation.addSecurityItem(new SecurityRequirement().addList("sessionCookie"));
        }
        PathItem item = paths.get(path);
        if (item == null) {
            item = new PathItem();
            paths.put(path, item);
        }
        item.setGet(operation);
    }

    private void addSearchPage(io.swagger.v3.oas.models.Paths paths, String path, String summary,
                               String description, boolean protectedPage) {
        Operation operation = htmlGetOperation(summary, description, "Job Search");
        for (Parameter parameter : searchParameters()) {
            operation.addParametersItem(parameter);
        }
        operation.responses(htmlResponses());
        if (protectedPage) {
            operation.addSecurityItem(new SecurityRequirement().addList("sessionCookie"));
        }
        PathItem item = paths.get(path);
        if (item == null) {
            item = new PathItem();
            paths.put(path, item);
        }
        item.setGet(operation);
    }

    private void addHtmlPost(io.swagger.v3.oas.models.Paths paths, String path, String summary,
                             String description, String tag, List<Parameter> parameters,
                             boolean protectedOperation) {
        Operation operation = htmlPostOperation(summary, description, tag, parameters);
        operation.getResponses().clear();
        operation.responses(htmlPostResponses());
        if (protectedOperation) {
            operation.addSecurityItem(new SecurityRequirement().addList("sessionCookie"));
        }
        operation.addSecurityItem(new SecurityRequirement().addList("csrfToken"));
        PathItem item = paths.get(path);
        if (item == null) {
            item = new PathItem();
            paths.put(path, item);
        }
        item.setPost(operation);
    }

    private void addParameterToExisting(io.swagger.v3.oas.models.Paths paths, String path,
                                        String method, Parameter parameter) {
        PathItem item = paths.get(path);
        if (item == null) {
            item = new PathItem();
            paths.put(path, item);
        }
        Operation operation = "GET".equals(method) ? item.getGet() : item.getPost();
        if (operation != null) {
            operation.addParametersItem(parameter);
        }
    }

    private Operation htmlGetOperation(String summary, String description, String tag) {
        return new Operation()
                .addTagsItem(tag)
                .summary(summary)
                .description(description);
    }

    private Operation htmlPostOperation(String summary, String description, String tag,
                                        List<Parameter> parameters) {
        Operation operation = new Operation()
                .addTagsItem(tag)
                .summary(summary)
                .description(description)
                .responses(new ApiResponses());
        Schema<?> formSchema = new Schema<>().type("object");
        Map<String, Schema> formProperties = new java.util.HashMap<>();
        boolean multipart = false;
        for (Parameter parameter : parameters) {
            if ("path".equals(parameter.getIn())) {
                operation.addParametersItem(parameter);
            } else {
                String descriptionText = parameter.getDescription() == null
                        ? parameter.getName()
                        : parameter.getDescription();
                Schema<?> property = parameter.getSchema();
                if (descriptionText.toLowerCase().contains("multipart file")
                        || descriptionText.toLowerCase().contains("pdf")) {
                    multipart = true;
                    property = new Schema<>().type("string").format("binary");
                }
                property.description(descriptionText);
                formProperties.put(parameter.getName(), property);
            }
        }
        formProperties.put("_csrf",
                new Schema<>().type("string")
                        .description("Spring Security CSRF form token"));
        formSchema.setProperties(formProperties);

        RequestBody requestBody = new RequestBody()
                .required(true)
                .content(new Content()
                        .addMediaType(
                                multipart ? "multipart/form-data" : "application/x-www-form-urlencoded",
                                new MediaType().schema(formSchema)));
        operation.setRequestBody(requestBody);
        return operation;
    }

    private ApiResponses htmlResponses() {
        ApiResponses responses = new ApiResponses();
        responses.addApiResponse("200",
                new ApiResponse().description("HTML page")
                        .content(htmlContent()));
        responses.addApiResponse("302", redirectResponse("Redirects to login or another application page."));
        responses.addApiResponse("403", plainResponse("Authenticated session lacks required access."));
        return responses;
    }

    private ApiResponses htmlPostResponses() {
        ApiResponses responses = new ApiResponses();
        responses.addApiResponse("200", new ApiResponse().description("HTML response")
                .content(htmlContent()));
        responses.addApiResponse("302", redirectResponse("Successful form handling redirects to the dashboard or source page."));
        responses.addApiResponse("400", plainResponse("Invalid form values."));
        responses.addApiResponse("403", plainResponse("Missing/invalid CSRF token or insufficient role."));
        responses.addApiResponse("404", plainResponse("Referenced record not found."));
        return responses;
    }

    private ApiResponse redirectResponse(String description) {
        return new ApiResponse().description(description)
                .headers(Map.of("Location",
                        new io.swagger.v3.oas.models.headers.Header()
                                .description("Redirect target")
                                .schema(new StringSchema())));
    }

    private ApiResponse plainResponse(String description) {
        return new ApiResponse().description(description)
                .content(new Content().addMediaType("text/plain",
                        new MediaType().schema(new Schema<>().type("string"))));
    }

    private Content htmlContent() {
        return new Content().addMediaType("text/html",
                new MediaType().schema(new Schema<>().type("string")));
    }

    private Parameter formParam(String name, String description, boolean required) {
        Parameter parameter = new Parameter()
                .in("formData")
                .name(name)
                .description(description)
                .required(required)
                .schema(new StringSchema());
        return parameter;
    }

    private Parameter pathParam(String name, String description) {
        return new Parameter()
                .in("path")
                .name(name)
                .description(description)
                .required(true)
                .schema(new Schema<>().type("integer").format("int32"));
    }

    private List<Parameter> searchParameters() {
        return List.of(
                searchParam("job", "Job title search"),
                searchParam("location", "City, state or country"),
                searchParam("partTime", "Part-time checkbox"),
                searchParam("fullTime", "Full-time checkbox"),
                searchParam("freelance", "Freelance checkbox"),
                searchParam("internship", "Internship checkbox"),
                searchParam("remoteOnly", "Remote-only checkbox"),
                searchParam("officeOnly", "Office-only checkbox"),
                searchParam("partialRemote", "Partial-remote checkbox"),
                searchParam("today", "Posted today"),
                searchParam("days7", "Posted in the last 7 days"),
                searchParam("days30", "Posted in the last 30 days")
        );
    }

    private Parameter searchParam(String name, String description) {
        return new Parameter()
                .in("query")
                .name(name)
                .description(description)
                .required(false)
                .schema(new StringSchema());
    }

    private Parameter queryParam(String name, String description) {
        return new Parameter()
                .in("query")
                .name(name)
                .description(description)
                .required(true)
                .schema(new StringSchema());
    }

    private List<Parameter> jobPostParameters() {
        return List.of(
                formParam("jobTitle", "Job title", false),
                formParam("jobType", "Part-time, Full-time, Freelance or Internship", false),
                formParam("salary", "Salary text", false),
                formParam("remote", "Remote-Only, Office-Only or Partial-Remote", false),
                formParam("descriptionOfJob", "Job description", false),
                formParam("jobLocationId.city", "City", false),
                formParam("jobLocationId.state", "State", false),
                formParam("jobLocationId.country", "Country", false),
                formParam("jobCompanyId.name", "Company name", false),
                formParam("jobCompanyId.logo", "Company logo name", false)
        );
    }

    private List<Parameter> seekerProfileParameters() {
        return List.of(
                formParam("userAccountId", "Candidate account identifier", false),
                formParam("firstName", "First name", false),
                formParam("lastName", "Last name", false),
                formParam("city", "City", false),
                formParam("state", "State", false),
                formParam("country", "Country", false),
                formParam("workAuthorization", "Work authorization", false),
                formParam("employmentType", "Employment type", false),
                formParam("profilePhoto", "Existing profile photo name", false),
                formParam("resume", "Existing resume name", false),
                formParam("image", "Candidate profile image multipart file", false),
                formParam("pdf", "Candidate resume PDF multipart file", false)
        );
    }

    private List<Parameter> recruiterProfileParameters() {
        return List.of(
                formParam("firstName", "First name", false),
                formParam("lastName", "Last name", false),
                formParam("city", "City", false),
                formParam("state", "State", false),
                formParam("country", "Country", false),
                formParam("company", "Company", false),
                formParam("profilePhoto", "Existing profile photo name", false),
                formParam("image", "Recruiter profile image multipart file", false)
        );
    }
}
