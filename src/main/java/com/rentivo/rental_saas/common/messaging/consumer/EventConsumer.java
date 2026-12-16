package com.rentivo.rental_saas.common.messaging.consumer;

import com.rentivo.rental_saas.common.exception.ResourceNotFoundException;
import com.rentivo.rental_saas.common.messaging.event.AccountCreatedEvent;
import com.rentivo.rental_saas.common.messaging.event.OtpEventType;
import com.rentivo.rental_saas.common.messaging.event.OtpRequestedEvent;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.repository.UserRepo;
import com.rentivo.rental_saas.service.OtpService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EventConsumer {
    private final OtpService otpService;
    //    private final NotificationService notificationService;
    private final UserRepo userRepo;

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory, JacksonJsonMessageConverter messageConverter
    ) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        return factory;
    }

    @RabbitListener(queues = "${rentivo.rabbitmq.queues.register-otp}")
    public void handleRegisterOtpRequest(OtpRequestedEvent event) {
        if (event.getEventType() == OtpEventType.REGISTER) {
            otpService.generateOtp(event.getUserId(), event.getEventType());
        }
    }

    @RabbitListener(queues = "${rentivo.rabbitmq.queues.login-otp}")
    public void handleLoginOtpRequest(OtpRequestedEvent event) {
        if (event.getEventType() == OtpEventType.LOGIN) {
            otpService.generateOtp(event.getUserId(), event.getEventType());
        }
    }

    @RabbitListener(queues = "${rentivo.rabbitmq.queues.reset-password-otp}")
    public void handlePasswordResetOtpRequest(OtpRequestedEvent event) {
        if (event.getEventType() == OtpEventType.PASSWORD_RESET) {
            otpService.generateOtp(event.getUserId(), event.getEventType());
        }
    }

    @RabbitListener(queues = "${rentivo.rabbitmq.queues.account-created}")
    public void handleAccountCreated(AccountCreatedEvent event) {
        Users user = userRepo.findById(event.getUserId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found")
                );

        System.out.println("User Email: " + user.getEmail());
        System.out.println("User Temporary Password: " + event.getTemporaryPassword());
//        notificationService.sendAccountCreatedEmail(
//                user.getEmail(),
//                event.getTemporaryPassword()
//        );
    }
}
