package com.tenemsa.platform.recruitment.careers;

import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Public directory of companies that are hiring. A company's page itself is /careers/{slug}. */
@RestController
@RequestMapping("/api/public/companies")
public class CompanyDirectoryController {

    private final JobBoardService board;
    public CompanyDirectoryController(JobBoardService board) { this.board = board; }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return board.directory(q, page, size);
    }
}
