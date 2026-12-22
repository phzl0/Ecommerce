/** Meu perfil → Segurança (etapa D1): aparelhos conectados com "Encerrar" e a atividade recente da conta. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { formatador, getJson, html, postJson, requireLogin } from "./common.js";
import { Icon } from "./experience.js";
import { confirmar } from "./confirmar.js";

const quando = valor => valor ? formatador("data", { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit" }).format(new Date(valor)) : "";
const ALERTA = new Set(["LOGIN_NOVO_APARELHO", "SENHA_ALTERADA", "SESSAO_ENCERRADA", "OUTRAS_SESSOES_ENCERRADAS"]);

export function SegurancaConta({ notify }) {
  const [painel, setPainel] = useState(null);
  const [erro, setErro] = useState("");
  const [ocupado, setOcupado] = useState(false);
  const carregar = () => getJson("/api/account/security").then(setPainel).catch(falha => {
    if (falha.code === "AUTH_REQUIRED") requireLogin(); else setErro("Não foi possível carregar a segurança da conta.");
  });
  useEffect(() => { carregar(); }, []);

  async function encerrar(sessao) {
    if (!(await confirmar({ title: "Encerrar esta sessão?", text: `${sessao.dispositivo} vai precisar entrar de novo com a senha.`, confirm: "Encerrar" }))) return;
    setOcupado(true);
    try { setPainel(await postJson(`/api/account/security/sessions/${sessao.id}/end`, {})); notify("Sessão encerrada"); }
    catch (falha) { setErro(falha.message || "Não foi possível encerrar a sessão."); }
    finally { setOcupado(false); }
  }
  async function encerrarOutras() {
    if (!(await confirmar({ title: "Sair de todos os outros aparelhos?", text: "Só este aparelho continua com a conta aberta.", confirm: "Encerrar todas" }))) return;
    setOcupado(true);
    try { await postJson("/api/account/security/sessions/end-others", {}); await carregar(); notify("Outras sessões encerradas"); }
    catch (falha) { setErro(falha.message || "Não foi possível encerrar as sessões."); }
    finally { setOcupado(false); }
  }

  if (erro && !painel) return html`<p className="lc-form-notice error" role="alert">${erro}</p>`;
  if (!painel) return html`<p role="status">Carregando aparelhos…</p>`;
  const outras = painel.sessoes.filter(s => !s.atual);
  return html`<section className="lc-account-panel lc-seguranca" aria-labelledby="seguranca-aparelhos">
      <header><h2 id="seguranca-aparelhos">Aparelhos conectados</h2>
        ${outras.length ? html`<button type="button" className="lc-link-button" disabled=${ocupado} onClick=${encerrarOutras}>Sair de todos os outros</button>` : null}</header>
      ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
      <ul className="lc-seguranca-lista">${painel.sessoes.map(s => html`<li key=${s.id}>
        <${Icon} name=${/Android|iPhone|iPad/.test(s.dispositivo) ? "phone" : "laptop"} />
        <span><strong>${s.dispositivo}</strong>
          <small>${s.atual ? "Este aparelho" : `Último uso em ${quando(s.ultimoUso)}`}${s.ip ? ` · rede ${s.ip}` : ""}</small></span>
        ${s.atual ? html`<em>Você está aqui</em>` : html`<button type="button" className="lc-btn lc-btn-secondary" disabled=${ocupado}
          aria-label=${`Encerrar sessão: ${s.dispositivo}`} onClick=${() => encerrar(s)}>Encerrar</button>`}
      </li>`)}</ul>
    </section>
    <section className="lc-account-panel lc-seguranca" aria-labelledby="seguranca-atividade">
      <header><h2 id="seguranca-atividade">Atividade recente</h2></header>
      <p className="lc-seguranca-nota">Avisamos por e-mail quando a conta entra por um aparelho novo e quando a senha muda.</p>
      ${painel.atividade.length ? html`<ol className="lc-seguranca-lista">${painel.atividade.map((e, i) => html`<li key=${i} data-alerta=${ALERTA.has(e.tipo) ? "sim" : null}>
        <${Icon} name=${e.tipo === "SENHA_ALTERADA" ? "lock" : ALERTA.has(e.tipo) ? "shield" : "check"} />
        <span><strong>${e.descricao}</strong><small>${quando(e.quando)}${e.dispositivo ? ` · ${e.dispositivo}` : ""}${e.ip ? ` · rede ${e.ip}` : ""}</small></span>
      </li>`)}</ol>` : html`<p>Nenhuma atividade registrada ainda.</p>`}
    </section>`;
}

/** Meu perfil → "Alterar e-mail" (etapa D2): pede a senha; o link vai para o e-mail novo e só lá a troca acontece. */
export function TrocarEmail({ atual }) {
  const [aberto, setAberto] = useState(false);
  const [form, setForm] = useState({ novoEmail: "", senhaAtual: "" });
  const [estado, setEstado] = useState({ ocupado: false, erro: "", enviadoPara: "" });
  async function enviar(event) {
    event.preventDefault();
    setEstado({ ocupado: true, erro: "", enviadoPara: "" });
    try {
      await postJson("/api/account/security/email-change", form);
      setEstado({ ocupado: false, erro: "", enviadoPara: form.novoEmail.trim() });
      setForm({ novoEmail: "", senhaAtual: "" });
      setAberto(false);
    } catch (falha) {
      if (falha.code === "AUTH_REQUIRED") requireLogin();
      else setEstado({ ocupado: false, erro: falha.message || "Não foi possível pedir a troca.", enviadoPara: "" });
    }
  }
  return html`<section className="lc-account-panel lc-seguranca" aria-labelledby="trocar-email">
    <header><h2 id="trocar-email">E-mail da conta</h2>
      ${aberto ? null : html`<button type="button" className="lc-link-button" onClick=${() => setAberto(true)}>Alterar</button>`}</header>
    <p className="lc-seguranca-nota">${atual}</p>
    ${estado.enviadoPara ? html`<p className="lc-form-notice" role="status">Enviamos um link para <strong>${estado.enviadoPara}</strong>. A troca só acontece quando você abrir o link (vale 30 minutos). Avisamos também o e-mail atual.</p>` : null}
    ${aberto ? html`<form className="lc-profile-form lc-troca-email" onSubmit=${enviar}>
      ${estado.erro ? html`<p className="lc-form-notice error" role="alert">${estado.erro}</p>` : null}
      <label>Novo e-mail<input type="email" required maxLength="160" autoComplete="email" value=${form.novoEmail}
        onChange=${e => setForm({ ...form, novoEmail: e.target.value })} /></label>
      <label>Senha atual<input type="password" required autoComplete="current-password" value=${form.senhaAtual}
        onChange=${e => setForm({ ...form, senhaAtual: e.target.value })} /></label>
      <div className="lc-troca-email-acoes">
        <button type="submit" className="lc-btn lc-btn-primary" disabled=${estado.ocupado}>${estado.ocupado ? "Enviando…" : "Enviar link de confirmação"}</button>
        <button type="button" className="lc-link-button" onClick=${() => { setAberto(false); setEstado({ ocupado: false, erro: "", enviadoPara: "" }); }}>Cancelar</button>
      </div>
    </form>` : null}
  </section>`;
}
