package com.luv2code.jobportal.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.entity.Skills;
import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.services.JobSeekerApplyService;
import com.luv2code.jobportal.services.JobSeekerProfileService;
import com.luv2code.jobportal.util.FileDownloadUtil;
import com.luv2code.jobportal.util.FileUploadUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Controller
@RequestMapping("/job-seeker-profile")
@Tag(name = "File Downloads", description = "Authenticated job-seeker file download operations")
public class JobSeekerProfileController {

    private JobSeekerProfileService jobSeekerProfileService;

    private UsersRepository usersRepository;

    private final JobSeekerApplyService jobSeekerApplyService;
    private final FileDownloadUtil fileDownloadUtil;

    @Value("${app.upload.image.max-size:5242880}")
    private long maxImageBytes;

    @Autowired
    public JobSeekerProfileController(
            JobSeekerProfileService jobSeekerProfileService,
            UsersRepository usersRepository,
            JobSeekerApplyService jobSeekerApplyService,
            FileDownloadUtil fileDownloadUtil
    ) {
        this.jobSeekerProfileService = jobSeekerProfileService;
        this.usersRepository = usersRepository;
        this.jobSeekerApplyService = jobSeekerApplyService;
        this.fileDownloadUtil = fileDownloadUtil;
    }

    @GetMapping("/")
    public String JobSeekerProfile(Model model){
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.getAuthorities().contains(new SimpleGrantedAuthority("Job Seeker"))) {
            throw new AccessDeniedException("Only Job Seekers can access this profile page.");
        }
        JobSeekerProfile jobSeekerProfile = new JobSeekerProfile();
        List<Skills> skills = new ArrayList<>();

        if (!(authentication instanceof AnonymousAuthenticationToken)){
            Users user = usersRepository.findByEmail(authentication.getName()).orElseThrow(()-> new UsernameNotFoundException("User not found."));
            Optional<JobSeekerProfile> seekerProfile = jobSeekerProfileService.getOne(user.getUserId());
            if (seekerProfile.isPresent()){
                jobSeekerProfile = seekerProfile.get();
                if (jobSeekerProfile.getSkills().isEmpty()){
                    skills.add(new Skills());
                    jobSeekerProfile.setSkills(skills);
                }
            }

            model.addAttribute("skills",skills);
            model.addAttribute("profile",jobSeekerProfile);
        }
        return "job-seeker-profile";
    }

    @PostMapping("/addNew")
    public String addNew(JobSeekerProfile jobSeekerProfile, @RequestParam("image") MultipartFile image,
                         @RequestParam("pdf") MultipartFile pdf, Model model,
                         RedirectAttributes redirectAttributes){
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.getAuthorities().contains(new SimpleGrantedAuthority("Job Seeker"))) {
            throw new AccessDeniedException("Only Job Seekers can update candidate profiles.");
        }
        Users user = usersRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found."));
        jobSeekerProfile.setUserId(user);
        jobSeekerProfile.setUserAccountId(user.getUserId());

        List<Skills> skillsList = new ArrayList<>();
        model.addAttribute("profile", jobSeekerProfile);
        model.addAttribute("skills", skillsList);

        for(Skills skills : jobSeekerProfile.getSkills()){
            skills.setJobSeekerProfile(jobSeekerProfile);
        }

        try{
            String uploadDir = "photos/candidate/" + jobSeekerProfile.getUserAccountId();
            if (!Objects.equals(image.getOriginalFilename(),"")){
                FileUploadUtil.validateImage(image, maxImageBytes);
                jobSeekerProfile.setProfilePhoto(
                        FileUploadUtil.saveFile(uploadDir, image.getOriginalFilename(), image));
            }
            if (!Objects.equals(pdf.getOriginalFilename(),"")){
                jobSeekerProfile.setResume(
                        FileUploadUtil.saveFile(uploadDir, pdf.getOriginalFilename(), pdf));
            }
        } catch (IOException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/job-seeker-profile/";
        }

        jobSeekerProfileService.addNew(jobSeekerProfile);

        return "redirect:/dashboard/";
    }

    @GetMapping("/{id}")
    public String candidateProfile(@PathVariable("id") int id, Model model){
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authentication is required.");
        }

        Optional<JobSeekerProfile> seekerProfile = jobSeekerProfileService.getOne(id);
        if (seekerProfile.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidate profile not found");
        }

        Users currentUser = usersRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found."));
        if (authentication.getAuthorities().contains(new SimpleGrantedAuthority("Job Seeker"))) {
            if (!Objects.equals(currentUser.getUserId(), id)) {
                throw new AccessDeniedException("You can only access your own candidate profile.");
            }
        } else if (authentication.getAuthorities().contains(new SimpleGrantedAuthority("Recruiter"))) {
            if (!jobSeekerApplyService.recruiterHasCandidateAccess(currentUser.getUserId(), id)) {
                throw new AccessDeniedException("You can only access profiles of applicants to your jobs.");
            }
        } else {
            throw new AccessDeniedException("Unknown role cannot access candidate profiles.");
        }

        model.addAttribute("profile", seekerProfile.get());
        return "job-seeker-profile";
    }

    @GetMapping("/file/{id}")
    public ResponseEntity<?> privateCandidateFile(
            @PathVariable("id") int candidateId,
            @RequestParam("fileName") String fileName) {
        if (fileName == null
                || fileName.isBlank()
                || fileName.indexOf('/') >= 0
                || fileName.indexOf('\\') >= 0
                || ".".equals(fileName)
                || "..".equals(fileName)) {
            return ResponseEntity.badRequest().build();
        }
        try {
            if (java.nio.file.Paths.get(fileName).isAbsolute()) {
                return ResponseEntity.badRequest().build();
            }
        } catch (RuntimeException exception) {
            return ResponseEntity.badRequest().build();
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Users currentUser = usersRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found."));

        boolean allowed;
        if (authentication.getAuthorities().contains(new SimpleGrantedAuthority("Job Seeker"))) {
            allowed = Objects.equals(currentUser.getUserId(), candidateId);
        } else if (authentication.getAuthorities().contains(new SimpleGrantedAuthority("Recruiter"))) {
            allowed = jobSeekerApplyService.recruiterHasCandidateAccess(
                    currentUser.getUserId(),
                    candidateId);
        } else {
            allowed = false;
        }

        if (!allowed) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            Resource resource = fileDownloadUtil.getFileAsResourse(
                    "photos/candidate/" + candidateId,
                    fileName);
            if (resource == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
            }
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"" + resource.getFilename() + "\"")
                    .body(resource);
        } catch (IOException exception) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/downloadResume")
    @Operation(
            summary = "Download a candidate resume",
            description = "Downloads the matching resume file for the requested candidate directory. "
                    + "Requires a valid JSESSIONID session established through form login.",
            security = @SecurityRequirement(name = "sessionCookie")
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Resume downloaded as an attachment",
                    content = @Content(
                            mediaType = "application/octet-stream",
                            schema = @Schema(type = "string", format = "binary")
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "The requested file directory could not be read",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Authentication is required",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "403",
                    description = "The authenticated session is not permitted",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "The requested resume was not found",
                    content = @Content(
                            mediaType = "text/plain",
                            schema = @Schema(type = "string", example = "File not found")
                    )
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "An unexpected server error occurred",
                    content = @Content
            )
    })
    public ResponseEntity<?> downloadResume(
            @Parameter(description = "Resume file name or name prefix", required = true)
            @RequestParam(value = "fileName") String fileName,
            @Parameter(description = "Candidate user/account identifier", required = true)
            @RequestParam(value = "userID") String userId){
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        final Integer candidateUserAccountId;
        try {
            candidateUserAccountId = Integer.valueOf(userId);
        } catch (NumberFormatException exception) {
            return ResponseEntity.badRequest().build();
        }

        Users currentUser = usersRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found."));

        boolean hasOwnResumeAccess =
                candidateUserAccountId.equals(currentUser.getUserId())
                && authentication.getAuthorities().contains(
                        new SimpleGrantedAuthority("Job Seeker"));

        boolean hasRecruiterCandidateAccess =
                authentication.getAuthorities().contains(
                        new SimpleGrantedAuthority("Recruiter"))
                && jobSeekerApplyService.recruiterHasCandidateAccess(
                        currentUser.getUserId(),
                        candidateUserAccountId
                );

        if (!hasOwnResumeAccess && !hasRecruiterCandidateAccess) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Resource resource = null;

        try {
            resource = fileDownloadUtil.getFileAsResourse("photos/candidate/" + userId, fileName);
        } catch (IOException io){
            return ResponseEntity.badRequest().build();
        }

        if (resource == null){
            return new ResponseEntity<>("File not found", HttpStatus.NOT_FOUND);
        }

        String contantType = "application/octet-stream";
        String headerValue = "attachment; filename=\"" + resource.getFilename() + "\"";

        return ResponseEntity.ok().contentType(MediaType.parseMediaType(contantType)).header(HttpHeaders.CONTENT_DISPOSITION, headerValue).body(resource);
    }
}
