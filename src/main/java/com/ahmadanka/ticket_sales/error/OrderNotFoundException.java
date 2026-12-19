package com.ahmadanka.ticket_sales.error;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.Map;

public class OrderNotFoundException extends RuntimeException{
}
