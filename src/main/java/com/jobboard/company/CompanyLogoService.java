package com.jobboard.company;

import com.jobboard.common.error.NotFoundException;
import com.jobboard.file.FileDownload;
import com.jobboard.file.FileInfo;
import com.jobboard.file.FileKind;
import com.jobboard.file.FileService;
import com.jobboard.file.StoredFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** The company logo: one image at a time, readable by anyone. */
@Service
public class CompanyLogoService {

    private final CompanyRepository companies;
    private final FileService files;

    public CompanyLogoService(CompanyRepository companies, FileService files) {
        this.companies = companies;
        this.files = files;
    }

    @Transactional
    public FileInfo upload(Long accountId, MultipartFile upload) {
        Company company = find(accountId);
        StoredFile logo = files.store(accountId, upload, FileKind.LOGO);
        StoredFile old = company.replaceLogo(logo);
        if (old != null) {
            files.delete(old);
        }
        return FileInfo.of(logo);
    }

    @Transactional
    public void delete(Long accountId) {
        StoredFile old = find(accountId).replaceLogo(null);
        if (old != null) {
            files.delete(old);
        }
    }

    /** Public: any company's logo, by company id. */
    @Transactional(readOnly = true)
    public FileDownload download(Long companyId) {
        StoredFile logo = find(companyId).getLogo();
        if (logo == null) {
            throw new NotFoundException("This company has no logo.");
        }
        return files.download(logo);
    }

    private Company find(Long accountId) {
        return companies.findById(accountId).orElseThrow(() -> new NotFoundException("Company not found."));
    }
}
