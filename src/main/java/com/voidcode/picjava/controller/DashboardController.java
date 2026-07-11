package com.voidcode.picjava.controller;

import java.util.List;

import com.voidcode.picjava.config.AppProperties;
import com.voidcode.picjava.service.AuthService;
import com.voidcode.picjava.web.Cookies;
import com.voidcode.picjava.web.Flash;
import com.voidcode.picjava.store.Picture;
import com.voidcode.picjava.store.PictureRepository;
import com.voidcode.picjava.util.Formats;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class DashboardController {

    static final long PAGE_SIZE = 20;

    public record PictureView(
            String id,
            String filename,
            String origName,
            String sizeLabel,
            String uploadedLabel,
            String dimensions) {
    }

    private final AppProperties props;
    private final PictureRepository pictures;
    private final AuthService auth;

    public DashboardController(AppProperties props, PictureRepository pictures, AuthService auth) {
        this.props = props;
        this.pictures = pictures;
        this.auth = auth;
    }

    @GetMapping("/dashboard")
    public String dashboard(@RequestParam(defaultValue = "1") String page,
                            HttpServletRequest request, HttpServletResponse response, Model model) {
        AuthService.Auth authInfo = auth.current(request).orElse(null);
        if (authInfo == null) {
            return "redirect:/login";
        }

        long total = pictures.count();
        long totalSize = pictures.totalSize();
        long totalPages = Math.max((total + PAGE_SIZE - 1) / PAGE_SIZE, 1);

        long currentPage = parsePage(page);
        currentPage = Math.clamp(currentPage, 1, totalPages);

        List<PictureView> views = pictures.listPage((currentPage - 1) * PAGE_SIZE, PAGE_SIZE).stream()
                .map(DashboardController::toView)
                .toList();

        Flash.from(request).ifPresent(f -> {
            model.addAttribute("flash", f.message());
            model.addAttribute("flashType", f.type());
        });
        Cookies.expire(response, Cookies.FLASH_COOKIE, props.secureCookies());

        model.addAttribute("user", authInfo.user());
        model.addAttribute("csrfToken", authInfo.csrfToken());
        model.addAttribute("pictures", views);
        model.addAttribute("totalCount", total);
        model.addAttribute("totalSizeLabel", Formats.size(totalSize));
        model.addAttribute("page", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pages", Formats.visiblePages(currentPage, totalPages));
        return "dashboard";
    }

    private static long parsePage(String page) {
        try {
            return Long.parseLong(page);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private static PictureView toView(Picture p) {
        String dims = "";
        if (p.width() > 0 && p.height() > 0) {
            dims = p.width() + "×" + p.height();
        }
        return new PictureView(
                p.id(),
                p.filename(),
                p.origName(),
                Formats.size(p.size()),
                Formats.time(p.uploadedAt()),
                dims);
    }
}
