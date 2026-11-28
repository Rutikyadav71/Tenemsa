package com.tenemsa.platform.recruitment.service;

import com.tenemsa.platform.recruitment.model.CandidateCv;
import com.tenemsa.platform.recruitment.model.CandidateCvFile;
import com.tenemsa.platform.recruitment.repository.CandidateCvFileRepository;
import com.tenemsa.platform.recruitment.repository.CandidateCvRepository;
import com.tenemsa.platform.recruitment.repository.CandidateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Optional;

/** CVs: PDF, DOC or DOCX up to 5 MB. The type is decided from the file's own first bytes, never from what the client claims. */
@Service
public class CvService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public record Download(String fileName, String contentType, byte[] bytes) {}
    /** A CV that passed the checks and is ready to store. */
    public record Checked(String fileName, String contentType, byte[] bytes) {}

    private final CandidateCvRepository cvs; private final CandidateCvFileRepository files; private final CandidateRepository candidates;

    public CvService(CandidateCvRepository cvs, CandidateCvFileRepository files, CandidateRepository candidates) {
        this.cvs = cvs; this.files = files; this.candidates = candidates;
    }

    /** Throws IllegalArgumentException with a plain message when the file is not an acceptable CV. */
    public Checked check(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Choose a CV file.");
        if (file.getSize() > MAX_BYTES) throw new IllegalArgumentException("The CV is too large. The limit is 5 MB.");
        byte[] b;
        try { b = file.getBytes(); } catch (IOException e) { throw new IllegalArgumentException("The CV could not be read."); }
        String type;
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') type = "application/pdf";
        else if (b.length >= 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4) type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        else if (b.length >= 4 && (b[0] & 0xFF) == 0xD0 && (b[1] & 0xFF) == 0xCF && (b[2] & 0xFF) == 0x11 && (b[3] & 0xFF) == 0xE0) type = "application/msword";
        else throw new IllegalArgumentException("Upload the CV as a PDF, DOC or DOCX file.");
        String ext = type.equals("application/pdf") ? "pdf" : type.equals("application/msword") ? "doc" : "docx";
        String name = file.getOriginalFilename() == null ? "cv" : file.getOriginalFilename();
        name = name.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>:*?|]", "").strip();
        if (name.toLowerCase(Locale.ROOT).endsWith("." + ext)) name = name.substring(0, name.length() - ext.length() - 1);
        if (name.isBlank()) name = "cv";
        if (name.length() > 100) name = name.substring(0, 100);
        return new Checked(name + "." + ext, type, b);
    }

    @Transactional
    public CandidateCv store(Long companyId, Long candidateId, Checked c) {
        candidates.findByIdAndCompanyId(candidateId, companyId).orElseThrow(() -> new IllegalArgumentException("That candidate no longer exists."));
        purge(companyId, candidateId);
        cvs.flush();
        CandidateCv m = new CandidateCv();
        m.setCompanyId(companyId); m.setCandidateId(candidateId); m.setFileName(c.fileName()); m.setContentType(c.contentType()); m.setSizeBytes((long) c.bytes().length);
        m = cvs.save(m);
        files.save(new CandidateCvFile(m.getId(), c.bytes()));
        return m;
    }

    public Optional<CandidateCv> meta(Long companyId, Long candidateId) { return cvs.findByCompanyIdAndCandidateId(companyId, candidateId); }

    public Download download(Long companyId, Long candidateId) {
        CandidateCv m = meta(companyId, candidateId).orElseThrow(() -> new IllegalArgumentException("This candidate has no CV."));
        CandidateCvFile f = files.findById(m.getId()).orElseThrow(() -> new IllegalArgumentException("This candidate has no CV."));
        return new Download(m.getFileName(), m.getContentType(), f.getContent());
    }

    @Transactional
    public void purge(Long companyId, Long candidateId) {
        cvs.findByCompanyIdAndCandidateId(companyId, candidateId).ifPresent(m -> { files.deleteById(m.getId()); cvs.delete(m); });
    }
}
