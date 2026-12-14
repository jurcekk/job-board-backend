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

    public UserCvService(UserRepository users, FileService files) {
        this.users = users;
        this.files = files;
    }

    @Transactional
    public FileInfo upload(Long accountId, MultipartFile upload) {
        User user = find(accountId);
        StoredFile cv = files.store(accountId, upload, FileKind.CV);
        StoredFile old = user.replaceCv(cv);
        if (old != null) {
            files.delete(old);
        }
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
        StoredFile old = find(accountId).replaceCv(null);
        if (old != null) {
            files.delete(old);
        }
    }

    private User find(Long accountId) {
        return users.findById(accountId).orElseThrow(() -> new NotFoundException("This user no longer exists."));
    }
}
