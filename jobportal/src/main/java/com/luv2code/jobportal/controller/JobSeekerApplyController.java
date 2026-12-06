package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.*;
import com.luv2code.jobportal.services.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Objects;

@Controller
public class JobSeekerApplyController {

    private final JobPostActivityService jobPostActivityService;
    private final UsersService usersService;
    private final JobSeekerApplyService jobSeekerApplyService;
    private final JobSeekerSaveService jobSeekerSaveService;
    private final RecruiterProfileService recruiterProfileService;
    private final JobSeekerProfileService jobSeekerProfileService;

    @Autowired
    public JobSeekerApplyController(JobPostActivityService jobPostActivityService, UsersService usersService, JobSeekerApplyService jobSeekerApplyService, JobSeekerSaveService jobSeekerSaveService, RecruiterProfileService recruiterProfileService, JobSeekerProfileService jobSeekerProfileService) {
        this.jobPostActivityService = jobPostActivityService;
        this.usersService = usersService;
        this.jobSeekerApplyService = jobSeekerApplyService;
        this.jobSeekerSaveService = jobSeekerSaveService;
        this.recruiterProfileService = recruiterProfileService;
        this.jobSeekerProfileService = jobSeekerProfileService;
    }

    @GetMapping("/applications/")
    public String applicationHistory(Model model) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.getAuthorities().contains(
                        new SimpleGrantedAuthority("Job Seeker"))) {
            throw new AccessDeniedException("Only Job Seekers can view application history.");
        }

        JobSeekerProfile seekerProfile =
                jobSeekerProfileService.getCurrentSeekerProfile();
        if (seekerProfile == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Job Seeker profile not found");
        }

        model.addAttribute(
                "applications",
                jobSeekerApplyService.getApplicationHistory(seekerProfile));
        model.addAttribute("user", usersService.getCurrentUserProfile());
        return "application-history";
    }

    @GetMapping("job-details-apply/{id}")
    public String display(@PathVariable("id") int id, Model model){
        model.addAttribute("applyList", List.of());
        JobPostActivity jobDetails;
        try {
            jobDetails = jobPostActivityService.getOne(id);
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
        }
        List<JobSeekerApply> jobSeekerApplyList = jobSeekerApplyService.getJobCandidates(jobDetails);
        List<JobSeekerSave> jobSeekerSaveList = jobSeekerSaveService.getJobCandidates(jobDetails);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof AnonymousAuthenticationToken)){
            if (authentication.getAuthorities().contains(new SimpleGrantedAuthority("Recruiter"))){
                RecruiterProfile user = recruiterProfileService.getCurrentRecruiterProfile();
                if (user == null
                        || jobDetails.getPostedById() == null
                        || !Objects.equals(jobDetails.getPostedById().getUserId(), user.getUserAccountId())) {
                    throw new AccessDeniedException("Only the job owner can view applicants.");
                }
                if (user != null){
                    model.addAttribute("applyList", jobSeekerApplyList);
                }
            }else if (authentication.getAuthorities().contains(new SimpleGrantedAuthority("Job Seeker"))) {
                JobSeekerProfile user = jobSeekerProfileService.getCurrentSeekerProfile();
                if (user != null){
                    boolean exists = false;
                    boolean saved = false;
                    for (JobSeekerApply jobSeekerApply : jobSeekerApplyList){
                        if (jobSeekerApply.getUserId().getUserAccountId() == user.getUserAccountId()){
                            exists = true;
                            break;
                        }
                    }
                    for (JobSeekerSave jobSeekerSave : jobSeekerSaveList){
                        if (jobSeekerSave.getUserId().getUserAccountId() == user.getUserAccountId()){
                            saved = true;
                            break;
                        }
                    }
                    model.addAttribute("alreadyApplied", exists);
                    model.addAttribute("alreadySaved", saved);
                }
            } else {
                throw new AccessDeniedException("Unknown role cannot view job details.");
            }
        }
        JobSeekerApply jobSeekerApply = new JobSeekerApply();
        model.addAttribute("applyJob", jobSeekerApply);

        model.addAttribute("jobDetails", jobDetails);
        model.addAttribute("user", usersService.getCurrentUserProfile());
        return "job-details";
    }

    @PostMapping("job-details/apply/{id}")
    public String apply(@PathVariable("id") int id, JobSeekerApply jobSeekerApply,
                        RedirectAttributes redirectAttributes){
       Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
       if (authentication == null
               || authentication instanceof AnonymousAuthenticationToken
               || !authentication.getAuthorities().contains(new SimpleGrantedAuthority("Job Seeker"))) {
           throw new AccessDeniedException("Only Job Seekers can apply for jobs.");
       }
       String currentUsername = authentication.getName();
       Users users = usersService.findByEmail(currentUsername);
       Optional<JobSeekerProfile> seekerProfile = jobSeekerProfileService.getOne(users.getUserId());
       JobPostActivity jobPostActivity;
       try {
           jobPostActivity = jobPostActivityService.getOne(id);
       } catch (RuntimeException exception) {
           throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
       }
       if (seekerProfile.isEmpty()) {
           throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job Seeker profile not found");
       }
       JobSeekerApply application = new JobSeekerApply();
       application.setUserId(seekerProfile.get());
       application.setJob(jobPostActivity);
       application.setApplyDate(new Date());
       if (!jobSeekerApplyService.addNew(application)) {
           redirectAttributes.addFlashAttribute("errorMessage", "You have already applied for this job.");
       } else {
           redirectAttributes.addFlashAttribute("successMessage", "Application submitted successfully.");
       }
       return "redirect:/dashboard/";
    }
}
