package com.uem.gestaosalas.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginController {

    @GetMapping("/login")
    public String paginaDeLogin() {
        return "login";
    }
}
