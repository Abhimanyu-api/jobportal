package com.luv2code.jobportal.services;

import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.repository.JobSeekerApplyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class JobSeekerApplyService {

    private final JobSeekerApplyRepository jobSeekerApplyRepository;
    private final JobSeekerApplyInsertService insertService;

    @Autowired
    public JobSeekerApplyService(JobSeekerApplyRepository jobSeekerApplyRepository,
                                 JobSeekerApplyInsertService insertService) {
        this.jobSeekerApplyRepository = jobSeekerApplyRepository;
        this.insertService = insertService;
    }

    public JobSeekerApplyService(JobSeekerApplyRepository jobSeekerApplyRepository) {
        this(jobSeekerApplyRepository, null);
    }

    public List<JobSeekerApply> getCandidatesJobs(JobSeekerProfile userAccountId){
        return jobSeekerApplyRepository.findByUserId(userAccountId);
    }
    public List<JobSeekerApply> getApplicationHistory(JobSeekerProfile userAccountId){
        return jobSeekerApplyRepository.findByUserIdOrderByApplyDateDesc(userAccountId);
    }
    public List<JobSeekerApply> getJobCandidates(JobPostActivity job){
        return jobSeekerApplyRepository.findByJob(job);
    }

    @Transactional
    public boolean addNew(JobSeekerApply jobSeekerApply) {
        if (jobSeekerApply.getUserId() == null || jobSeekerApply.getJob() == null) {
            throw new IllegalArgumentException("User profile and job are required");
        }
        if (jobSeekerApplyRepository.existsByUserIdAndJob(
                jobSeekerApply.getUserId(),
                jobSeekerApply.getJob())) {
            return false;
        }
        try {
            if (insertService == null) {
                jobSeekerApplyRepository.saveAndFlush(jobSeekerApply);
            } else {
                insertService.insert(jobSeekerApply);
            }
            return true;
        } catch (DataIntegrityViolationException exception) {
            if (jobSeekerApplyRepository.existsByUserIdAndJob(
                    jobSeekerApply.getUserId(),
                    jobSeekerApply.getJob())) {
                return false;
            }
            throw exception;
        }
    }

    public boolean recruiterHasCandidateAccess(Integer recruiterUserId, Integer candidateUserAccountId) {
        return jobSeekerApplyRepository
                .existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                        candidateUserAccountId,
                        recruiterUserId
                );
    }
}
