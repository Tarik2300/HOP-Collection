package dk.hop.collection.controller;

import dk.hop.collection.service.RegistrationService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping("/register")
    public String registrationForm() {
        return "register";
    }

    @PostMapping("/register")
    public String register(@RequestParam(name = "username", defaultValue = "") String username,
                           @RequestParam(name = "password", defaultValue = "") String password,
                           Model model, HttpServletResponse response) {
        try {
            registrationService.register(username, password);
            return "redirect:/register?created";
        } catch (IllegalArgumentException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("error", exception.getMessage());
        } catch (DataIntegrityViolationException exception) {
            // The unique database constraint also catches simultaneous registrations.
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            model.addAttribute("error", "That username is already taken.");
        }
        model.addAttribute("username", username);
        return "register";
    }
}
