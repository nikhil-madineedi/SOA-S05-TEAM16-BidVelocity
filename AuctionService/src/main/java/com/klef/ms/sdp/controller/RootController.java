package com.klef.ms.sdp.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class RootController {

    @GetMapping("/")
    public String rootToActuatorInfo() {
        return "forward:/actuator/info";
    }

    @GetMapping({"/swagger-ui", "/swagger-ui/"})
    public String redirectToSwagger() {
        return "redirect:/swagger-ui/index.html";
    }
}
