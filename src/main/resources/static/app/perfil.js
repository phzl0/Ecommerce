/** Meus dados, segurança e progresso do perfil. Carregado só quando aberto. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import {
  AppLink,
  getJson,
  html,
  parseRoute,
  putJson,
  requireLogin,
  pontos,
} from "./common.js";
import { PasswordStrength } from "./experience.js";
import { CompleteRegistration } from "./compra.js";
import { SeloNivel, XpBar } from "./jogo.js";
import { PerfilJogador } from "./jogador.js";
import { ColecaoSelos } from "./eventos.js";
import { SegurancaConta, TrocarEmail } from "./seguranca-conta.js";
import { FotoPerfil } from "./conta-cupons.js";

function ProfileProgress() {
  const [dashboard, setDashboard] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    getJson("/api/pass/current")
      .then(data => { if (active) setDashboard(data); })
      .catch(() => { if (active) setError("Não foi possível carregar seu progresso."); });
    return () => { active = false; };
  }, []);

  if (error) return html`<p role="alert" className="lc-form-notice error">${error}</p>`;
  if (!dashboard) return html`<p role="status">Carregando progresso…</p>`;

  const completed = [
    ...dashboard.missoesDiarias, ...dashboard.missoesSemanais, ...dashboard.missoesMensais,
  ].filter(mission => mission.concluida).length;
  const rewards = dashboard.niveis.filter(reward => reward.disponivelParaResgate && !reward.resgatado).length;
  const history = dashboard.historico.slice(0, 6);
  const maxXp = Math.max(1, ...history.map(entry => Math.abs(entry.xpGanho)));

  // Dois cards (redesenho, etapa 5): progresso (XP, nível, missões e prêmios) e últimos ganhos de XP.
  // A coleção de selos de eventos fica embaixo (voltou para cá quando a página /eventos foi refeita, 22/12/2026).
  return html`<div className="lc-profile-progress">
    <section className="lc-profile-card lc-profile-resumo" aria-labelledby="profile-hud-title">
      <div className="lc-jogo-painel lc-profile-hud">
        <${SeloNivel} nivel=${dashboard.nivelAtual} />
        <div>
          <small className="lc-bau-rotulo">${dashboard.temporadaNome}</small>
          <h2 id="profile-hud-title">Seu progresso</h2>
          <${XpBar} atual=${Math.min(dashboard.xpNoNivelAtual, dashboard.xpPorNivel)} total=${dashboard.xpPorNivel} />
          <p>${dashboard.nivelAtual >= dashboard.totalNiveis ? "Último nível alcançado" : `Faltam ${pontos(dashboard.xpParaProximoNivel)} XP para o próximo nível`} · ${dashboard.temporadaPeriodo}</p>
        </div>
      </div>
      <dl className="lc-profile-metrics">
        <div><dt>XP na temporada</dt><dd>${dashboard.xpTotal}</dd></div>
        <div><dt>Nível atual</dt><dd>${dashboard.nivelAtual}<small> / ${dashboard.totalNiveis}</small></dd></div>
        <div><dt>Missões concluídas</dt><dd>${completed}</dd></div>
        <div><dt>Prêmios disponíveis</dt><dd>${rewards}</dd></div>
      </dl>
      <nav className="lc-profile-atalhos" aria-label="Gamificação">
        <${AppLink} href="/passe" className="lc-btn lc-btn-primary">Abrir passe<//>
        <${AppLink} href="/passe/missoes">Missões →<//><${AppLink} href="/conta/beneficios">Meu Baú →<//><${AppLink} href="/conta/vip">Meu VIP →<//>
        <${AppLink} href="/eventos">Eventos →<//>
      </nav>
    </section>
    <section className="lc-profile-card lc-profile-history" aria-labelledby="profile-xp-title">
      <h2 id="profile-xp-title">Últimos ganhos de XP</h2>
      ${history.length === 0 ? html`<p>Seu histórico aparece quando você ganha XP.</p>`
        : html`<ul>${history.map((entry, index) => html`<li key=${index}>
            <div><strong>${entry.descricao}</strong><small>${entry.criadoEm}</small></div>
            <div className="lc-profile-xp-track" aria-hidden="true"><span style=${{width: `${Math.abs(entry.xpGanho) / maxXp * 100}%`}}></span></div>
            <strong>${entry.xpGanho > 0 ? "+" : ""}${pontos(entry.xpGanho)} XP</strong>
          </li>`)}</ul>`}
    </section>
  </div>
  <${ColecaoSelos} />`;
}

export function ProfilePage({ auth, route, onAuthRefresh, notify }) {
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ nome: "", senha: "" });
  const [message, setMessage] = useState("");
  const [saving, setSaving] = useState(false);
  const tab = parseRoute(route).params.get("aba");
  const active = ["progresso", "seguranca", "jogador"].includes(tab) ? tab : "conta";

  useEffect(() => {
    setMessage("");
    setForm(current => ({ ...current, senha: "", senhaAtual: "" }));
  }, [active]);

  useEffect(() => {
    let active = true;
    getJson("/api/account/profile")
      .then(response => {
        if (!active) return;
        setProfile(response);
        setForm({ nome: response.nome || "", senha: "", senhaAtual: "" });
      })
      .catch(error => {
        if (!active) return;
        if (error.code === "AUTH_REQUIRED") requireLogin();
        else setMessage("Não foi possível carregar o perfil.");
      });
    return () => { active = false; };
  }, []);

  async function submitProfile(event) {
    event.preventDefault();
    setSaving(true);
    setMessage("");
    try {
      const response = await putJson("/api/account/profile", form);
      setProfile(response);
      setForm({ nome: response.nome, senha: "", senhaAtual: "" });
      notify(form.senha ? "Senha alterada. Outras sessões foram encerradas." : "Perfil atualizado");
      onAuthRefresh();
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") requireLogin();
      else setMessage(error.message || "Não foi possível atualizar o perfil.");
    } finally {
      setSaving(false);
    }
  }

  return html`<main className="lc-page lc-profile-page">
    <header className="lc-account-head"><h1>${active === "progresso" ? "Progresso e XP" : active === "seguranca" ? "Segurança" : active === "jogador" ? "Perfil de jogador" : "Meu perfil"}</h1>
      ${active === "conta" ? html`<p>Seus dados de cadastro.</p>` : active === "seguranca" ? html`<p>Senha, aparelhos conectados e atividade da conta.</p>`
        : active === "jogador" ? html`<p>Como os outros clientes veem você nas avaliações e no seu perfil.</p>` : null}</header>
    ${message && (!profile || !["progresso", "jogador"].includes(active)) ? html`<p className="lc-form-notice error" role="alert">${message}</p>` : null}
    ${!profile ? !message ? html`<p role="status">Carregando perfil…</p>` : null
      : active === "progresso" ? html`<${ProfileProgress} />`
      : active === "jogador" ? html`<${PerfilJogador} notify=${notify} />`
      : html`
        <form key=${active} className="lc-profile-form lc-account-panel" onSubmit=${submitProfile}>
          ${active === "conta" ? html`
            <label>Nome completo<input required minLength="2" maxLength="100" autoComplete="name"
              value=${form.nome} onChange=${event => setForm({...form, nome: event.target.value})} /></label>
            <label>E-mail<input type="email" value=${profile.email} readOnly /></label>
            ${profile.cpfMascarado ? html`<label>CPF<input value=${profile.cpfMascarado} readOnly /></label>` : null}`
          : html`
            <label>Nova senha<input type="password" autoComplete="new-password" required minLength="8" maxLength="72"
              aria-describedby="profile-password-strength"
              value=${form.senha} onChange=${event => setForm({...form, senha: event.target.value})} /></label>
            ${form.senha ? html`<${PasswordStrength} password=${form.senha} id="profile-password-strength" />
              <label>Senha atual<input type="password" autoComplete="current-password" required
                value=${form.senhaAtual || ""} onChange=${event => setForm({...form, senhaAtual: event.target.value})} /></label>` : null}`}
          <button type="submit" className="lc-btn lc-btn-primary" disabled=${saving}>
            ${saving ? "Salvando…" : "Salvar alterações"}
          </button>
        </form>
        ${active === "seguranca" ? html`<${SegurancaConta} notify=${notify} />` : null}
        ${active === "conta" ? html`<${FotoPerfil} auth=${auth} onChange=${onAuthRefresh} notify=${notify} />` : null}
        ${active === "conta" && profile.role === "CLIENTE" ? html`<${TrocarEmail} atual=${profile.email} />` : null}
        ${active === "conta" && !profile.cadastroCompleto ? html`<${CompleteRegistration} askCpf=${!profile.cpfMascarado}
          intro=${profile.cpfMascarado ? null : "Sua conta foi criada antes da exigência de CPF. Complete para poder comprar."}
          onDone=${() => { getJson("/api/account/profile").then(setProfile); onAuthRefresh(); notify("Cadastro completo"); }} />` : null}`}
  </main>`;
}
