package com.luv2code.jobportal.services;

import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.repository.JobSeekerApplyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobSeekerApplyInsertService {

    private final JobSeekerApplyRepository repository;

    public JobSeekerApplyInsertService(JobSeekerApplyRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insert(JobSeekerApply application) {
        repository.saveAndFlush(application);
    }
}
