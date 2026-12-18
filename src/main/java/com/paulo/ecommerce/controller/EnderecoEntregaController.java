package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.EnderecoEntrega;
import com.paulo.ecommerce.repository.EnderecoEntregaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Endereços da conta. /address lê e grava o principal; /addresses cuida da lista. */
@RestController
@RequestMapping("/api/account")
public class EnderecoEntregaController {
  static final int LIMITE = com.paulo.ecommerce.service.EnderecoCompraService.LIMITE;
  private final EnderecoEntregaRepository enderecos;
  private final UsuarioRepository usuarios;
  /** Conta a ação nas missões do passe depois de gravada (MissoesContaService): endereço salvo pode completar o perfil. */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private org.springframework.context.ApplicationEventPublisher eventosPasse;

  public EnderecoEntregaController(EnderecoEntregaRepository enderecos, UsuarioRepository usuarios) {
    this.enderecos = enderecos;
    this.usuarios = usuarios;
  }

  public record Dados(
      Long id,
      boolean principal,
      @Size(max = 40) String apelido,
      @NotBlank @Pattern(regexp = "[0-9]{5}-?[0-9]{3}") String cep,
      @NotBlank @Size(max = 120) String endereco,
      @NotBlank @Size(max = 20) String numero,
      @Size(max = 80) String complemento,
      @NotBlank @Size(max = 80) String bairro,
      @NotBlank @Size(max = 80) String cidade,
      @NotBlank @Pattern(regexp = "(?i)AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO") String estado) {}

  @GetMapping("/address")
  public ResponseEntity<Dados> principal(@AuthenticationPrincipal UserDetails user) {
    var usuario = usuarios.findByEmail(user.getUsername()).orElseThrow();
    return enderecos.findByUsuarioIdAndPrincipalTrue(usuario.getId()).map(this::dados).map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.noContent().build());
  }

  @PutMapping("/address")
  @Transactional
  public Dados salvarPrincipal(@AuthenticationPrincipal UserDetails user, @Valid @RequestBody Dados entrada) {
    Long usuario = bloquear(user);
    var endereco = enderecos.findByUsuarioIdAndPrincipalTrue(usuario).orElseGet(EnderecoEntrega::new);
    endereco.usuarioId = usuario;
    endereco.principal = true;
    var salvo = dados(enderecos.save(preencher(endereco, entrada)));
    if (eventosPasse != null) eventosPasse.publishEvent(com.paulo.ecommerce.service.AcaoPasseEvento.conta(user.getUsername()));
    return salvo;
  }

  @GetMapping("/addresses")
  public List<Dados> listar(@AuthenticationPrincipal UserDetails user) {
    return lista(usuarios.findByEmail(user.getUsername()).orElseThrow().getId());
  }

  @PostMapping("/addresses")
  @Transactional
  @ResponseStatus(HttpStatus.CREATED)
  public List<Dados> adicionar(@AuthenticationPrincipal UserDetails user, @Valid @RequestBody Dados entrada) {
    Long usuario = bloquear(user);
    long total = enderecos.countByUsuarioId(usuario);
    if (total >= LIMITE)
      throw new IllegalArgumentException("Você já tem " + LIMITE + " endereços salvos. Remova algum para adicionar outro.");
    var endereco = new EnderecoEntrega();
    endereco.usuarioId = usuario;
    endereco.principal = total == 0 || entrada.principal();
    if (endereco.principal) enderecos.desmarcarPrincipal(usuario);
    enderecos.saveAndFlush(preencher(endereco, entrada));
    if (total == 0 && eventosPasse != null)
      eventosPasse.publishEvent(com.paulo.ecommerce.service.AcaoPasseEvento.conta(user.getUsername()));
    return lista(usuario);
  }

  @PutMapping("/addresses/{id}")
  @Transactional
  public List<Dados> alterar(@AuthenticationPrincipal UserDetails user, @PathVariable Long id, @Valid @RequestBody Dados entrada) {
    Long usuario = bloquear(user);
    if (entrada.principal()) enderecos.desmarcarPrincipal(usuario);
    var endereco = doUsuario(id, usuario);
    preencher(endereco, entrada);
    if (entrada.principal()) endereco.principal = true;
    enderecos.saveAndFlush(endereco);
    return lista(usuario);
  }

  @PutMapping("/addresses/{id}/principal")
  @Transactional
  public List<Dados> tornarPrincipal(@AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
    Long usuario = bloquear(user);
    doUsuario(id, usuario);
    enderecos.desmarcarPrincipal(usuario);
    var endereco = doUsuario(id, usuario);
    endereco.principal = true;
    enderecos.saveAndFlush(endereco);
    return lista(usuario);
  }

  /** Pedidos guardam o próprio endereço: remover daqui não muda nenhuma compra. */
  @DeleteMapping("/addresses/{id}")
  @Transactional
  public List<Dados> remover(@AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
    Long usuario = bloquear(user);
    var endereco = doUsuario(id, usuario);
    enderecos.delete(endereco);
    enderecos.flush();
    if (endereco.principal)
      enderecos.findByUsuarioIdOrderByPrincipalDescIdDesc(usuario).stream().findFirst().ifPresent(outro -> {
        outro.principal = true;
        enderecos.saveAndFlush(outro);
      });
    return lista(usuario);
  }

  private Long bloquear(UserDetails user) {
    return usuarios.findLockedByEmail(user.getUsername()).orElseThrow().getId();
  }

  private EnderecoEntrega doUsuario(Long id, Long usuario) {
    return enderecos.findByIdAndUsuarioId(id, usuario).orElseThrow(() -> new RecursoNaoEncontradoException("Endereço", id));
  }

  private List<Dados> lista(Long usuario) {
    return enderecos.findByUsuarioIdOrderByPrincipalDescIdDesc(usuario).stream().map(this::dados).toList();
  }

  private static EnderecoEntrega preencher(EnderecoEntrega endereco, Dados entrada) {
    endereco.apelido = entrada.apelido() == null || entrada.apelido().isBlank() ? null : entrada.apelido().trim();
    endereco.cep = entrada.cep().replace("-", "");
    endereco.endereco = entrada.endereco().trim();
    endereco.numero = entrada.numero().trim();
    endereco.complemento = entrada.complemento() == null ? "" : entrada.complemento().trim();
    endereco.bairro = entrada.bairro().trim();
    endereco.cidade = entrada.cidade().trim();
    endereco.estado = entrada.estado().toUpperCase(Locale.ROOT);
    return endereco;
  }

  private Dados dados(EnderecoEntrega e) {
    return new Dados(e.id, e.principal, e.apelido, e.cep, e.endereco, e.numero, e.complemento, e.bairro, e.cidade, e.estado);
  }
}
