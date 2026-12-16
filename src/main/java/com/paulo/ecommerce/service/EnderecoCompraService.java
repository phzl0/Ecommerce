package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.api.CheckoutRequest;
import com.paulo.ecommerce.model.EnderecoEntrega;
import com.paulo.ecommerce.repository.EnderecoEntregaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Guarda na conta o endereço usado numa compra, para o cliente não digitar de novo. */
@Service
public class EnderecoCompraService {
  public static final int LIMITE = 10;
  private final EnderecoEntregaRepository enderecos;
  private final UsuarioRepository usuarios;

  public EnderecoCompraService(EnderecoEntregaRepository enderecos, UsuarioRepository usuarios) {
    this.enderecos = enderecos;
    this.usuarios = usuarios;
  }

  /** Não repete um endereço já salvo nem passa do limite; o primeiro da conta vira o principal. */
  @Transactional
  public boolean guardar(String email, CheckoutRequest compra) {
    // O campo da conta é mais curto que o do pedido: melhor não guardar do que guardar cortado.
    if (compra.getEndereco().trim().length() > 120) return false;
    Long usuario = usuarios.findLockedByEmail(email).orElseThrow().getId();
    var salvos = enderecos.findByUsuarioIdOrderByPrincipalDescIdDesc(usuario);
    String cep = compra.getCep().replace("-", ""), numero = compra.getNumero().trim();
    String complemento = compra.getComplemento() == null ? "" : compra.getComplemento().trim();
    boolean repetido = salvos.stream().anyMatch(e -> e.cep.equals(cep) && e.numero.equalsIgnoreCase(numero)
        && e.endereco.equalsIgnoreCase(compra.getEndereco().trim())
        && (e.complemento == null ? "" : e.complemento).equalsIgnoreCase(complemento));
    if (repetido || salvos.size() >= LIMITE) return false;
    var novo = new EnderecoEntrega();
    novo.usuarioId = usuario;
    novo.principal = salvos.isEmpty();
    novo.cep = cep;
    novo.endereco = compra.getEndereco().trim();
    novo.numero = numero;
    novo.complemento = complemento;
    novo.bairro = compra.getBairro().trim();
    novo.cidade = compra.getCidade().trim();
    novo.estado = compra.getEstado().toUpperCase(Locale.ROOT);
    enderecos.save(novo);
    return true;
  }
}
