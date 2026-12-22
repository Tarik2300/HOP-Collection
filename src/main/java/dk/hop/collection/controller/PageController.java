package dk.hop.collection.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    @GetMapping({"/", "/index.html"})
    public String home() {
        return "index";
    }

    @GetMapping("/collection.html")
    public String collection() {
        return "collection";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }
}
