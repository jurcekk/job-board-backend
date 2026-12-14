package com.jobboard.user;

import com.jobboard.common.error.NotFoundException;
import com.jobboard.file.FileDownload;
import com.jobboard.file.FileInfo;
import com.jobboard.file.FileKind;
import com.jobboard.file.FileService;
import com.jobboard.file.StoredFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** The user's CV: one PDF at a time. Uploading a new one replaces the old one. */
@Service
public class UserCvService {

    private final UserRepository users;
    private final FileService files;
    private final CvUsage cvUsage;

    public UserCvService(UserRepository users, FileService files, CvUsage cvUsage) {
        this.users = users;
        this.files = files;
        this.cvUsage = cvUsage;
    }

    @Transactional
    public FileInfo upload(Long accountId, MultipartFile upload) {
        User user = find(accountId);
        StoredFile cv = files.store(accountId, upload, FileKind.CV);
        deleteIfUnused(user.replaceCv(cv));
        return FileInfo.of(cv);
    }

    @Transactional(readOnly = true)
    public FileDownload download(Long accountId) {
        StoredFile cv = find(accountId).getCv();
        if (cv == null) {
            throw new NotFoundException("You haven't uploaded a CV.");
        }
        return files.download(cv);
    }

    /** Deleting a CV that isn't there is fine: the result is the same, "no CV". */
    @Transactional
    public void delete(Long accountId) {
        deleteIfUnused(find(accountId).replaceCv(null));
    }

    /**
     * Deletes a CV that is no longer the current one, unless an application still uses it: the company
     * must keep receiving the CV the user applied with. Such a file is deleted with the account.
     */
    @Transactional
    public void deleteIfUnused(StoredFile old) {
        if (old != null && !cvUsage.isInUse(old)) {
            files.delete(old);
        }
    }

    private User find(Long accountId) {
        return users.findById(accountId).orElseThrow(() -> new NotFoundException("This user no longer exists."));
    }
}
