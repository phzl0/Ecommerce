package com.paulo.ecommerce.config;

import com.paulo.ecommerce.exception.*;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(annotations = RestController.class)
@Order(0)
public class ApiExceptionHandler {
  @ExceptionHandler({
    IllegalArgumentException.class,
    IllegalStateException.class,
    EstoqueInsuficienteException.class,
    CarrinhoVazioException.class
  })
  public ResponseEntity<Map<String, String>> invalid(
      RuntimeException error, jakarta.servlet.http.HttpServletRequest request) {
    return ResponseEntity.badRequest()
        .body(
            Map.of(
                "message",
                error.getMessage() == null ? "Solicitação inválida." : error.getMessage()));
  }

  /** 409 com código próprio: a vitrine mostra o formulário para completar o cadastro. */
  @ExceptionHandler(CadastroIncompletoException.class)
  public ResponseEntity<Map<String, String>> cadastroIncompleto(CadastroIncompletoException error) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(Map.of("message", error.getMessage(), "code", CadastroIncompletoException.CODIGO));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException error) {
    var campos = new java.util.LinkedHashMap<String, String>();
    for (var campo : error.getBindingResult().getFieldErrors())
      campos.putIfAbsent(campo.getField(), campo.getDefaultMessage() == null ? "Confira este campo." : campo.getDefaultMessage());
    return ResponseEntity.badRequest().body(Map.of("message", "Confira os campos informados.", "campos", campos));
  }

  @ExceptionHandler(CamposInvalidosException.class)
  public ResponseEntity<Map<String, Object>> camposInvalidos(CamposInvalidosException error) {
    return ResponseEntity.badRequest().body(Map.of("message", error.getMessage(), "campos", error.getCampos()));
  }
}
