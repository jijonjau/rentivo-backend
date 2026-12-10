package com.rentivo.rental_saas.notifications;

import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final JavaMailSender mailSender;

    public void sendOtpEmail(String email, String otp) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("Rentivo - OTP Verification");
        message.setText(
                "Your Rentivo verification code is: " + otp + "\n\nThis code expires in 5 minutes");
        mailSender.send(message);
    }

    public void sendAccountCreatedEmail(
            String email,
            String temporaryPassword
    ) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("Welcome to Rentivo - Your Account Details");

        message.setText("""
                Welcome to Rentivo!
                
                Your account has been created successfully.
                
                Login email: %s
                Temporary password: %s
                
                Please log in to Rentivo, verify your email using the OTP
                sent to you, and change your temporary password.
                
                Regards,
                Rentivo Team
                """.formatted(email, temporaryPassword));

        mailSender.send(message);
    }
}
