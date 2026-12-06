package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.RecruiterProfile;
import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.services.RecruiterProfileService;
import com.luv2code.jobportal.util.FileUploadUtil;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import com.luv2code.jobportal.util.FileDownloadUtil;
import com.luv2code.jobportal.util.FileUploadUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Objects;
import java.util.Optional;

@Controller
@RequestMapping("/recruiter-profile")
public class RecruiterProfileController {

    private final UsersRepository usersRepository;

    private final RecruiterProfileService recruiterProfileService;
    private final FileDownloadUtil fileDownloadUtil;
    @Value("${app.upload.image.max-size:5242880}")
    private long maxImageBytes;

    public RecruiterProfileController(UsersRepository usersRepository,
                                      RecruiterProfileService recruiterProfileService,
                                      FileDownloadUtil fileDownloadUtil) {
        this.usersRepository = usersRepository;
        this.recruiterProfileService = recruiterProfileService;
        this.fileDownloadUtil = fileDownloadUtil;
    }

    @GetMapping("/")
    public  String recruiterProfile(Model model){
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.getAuthorities().contains(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("Recruiter"))) {
            throw new AccessDeniedException("Only Recruiters can access this profile page.");
        }
        if (!(authentication instanceof AnonymousAuthenticationToken)) {
            String currentUsername = authentication.getName();
            Users users = usersRepository.findByEmail(currentUsername).orElseThrow(()->new UsernameNotFoundException("Could not " + "found user"));
            Optional<RecruiterProfile> recruiterProfile = recruiterProfileService.getOne(users.getUserId());

            if (!recruiterProfile.isEmpty())
                model.addAttribute("profile", recruiterProfile.get());
        }
        return "recruiter_profile";
    }

    @GetMapping("/photo")
    public ResponseEntity<?> recruiterPhoto(@RequestParam("fileName") String fileName) {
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
                || !authentication.getAuthorities().contains(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("Recruiter"))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Users currentUser = usersRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found."));

        try {
            Resource resource = fileDownloadUtil.getFileAsResourse(
                    "photos/recruiter/" + currentUser.getUserId(),
                    fileName);
            if (resource == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
            }
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"" + resource.getFilename() + "\"")
                    .body(resource);
        } catch (Exception exception) {
            return ResponseEntity.badRequest().build();
        }
    }

    @PostMapping("/addNew")
    public String addNew(RecruiterProfile recruiterProfile, @RequestParam("image")MultipartFile multipartFile,
                         Model model, RedirectAttributes redirectAttributes){
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.getAuthorities().contains(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("Recruiter"))) {
            throw new AccessDeniedException("Only Recruiters can update recruiter profiles.");
        }
        String currentUsername = authentication.getName();
        Users users = usersRepository.findByEmail(currentUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Could not found user"));
        recruiterProfile.setUserId(users);
        recruiterProfile.setUserAccountId(users.getUserId());
        model.addAttribute("profile", recruiterProfile);
        try {
            if (!multipartFile.isEmpty()) {
                FileUploadUtil.validateImage(multipartFile, maxImageBytes);
                String uploadDir = "photos/recruiter/" + recruiterProfile.getUserAccountId();
                recruiterProfile.setProfilePhoto(
                        FileUploadUtil.saveFile(
                                uploadDir,
                                multipartFile.getOriginalFilename(),
                                multipartFile));
            }
        }catch (Exception ex){
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/recruiter-profile/";
        }
        recruiterProfileService.addNew(recruiterProfile);
        return "redirect:/dashboard/";
    }
}
