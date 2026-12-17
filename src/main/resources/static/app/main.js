import React, {
  useEffect,
  useMemo,
  useRef,
  useState,
  createRoot,
} from "./vendor/react-bundle.js";

import {
  AppLink, ProductCard, buildLoginUrl, currency, getCsrfToken, getJson, html, moveCarousel,
  navigate, parseRoute, postJson, putJson, readStorage, requireLogin, reviewMissionLabel, trackPassAction, usePageTitle,
} from "./common.js";
import { Footer, NavBar } from "./layout.js";
import { HomePage, ProductShelf } from "./home.js";
import { FavoritesPage, loadFavorites } from "./favoritos.js";
import { cartItem, useCart } from "./sacola.js";
import { AuthPage, EventBadges, PassEvents, Icon, PasswordStrength } from "./experience.js";
import { MailPage } from "./correio.js";
import { CompareBar, ComparePage } from "./comparar.js";
import { GainToast, NoticeToast } from "./pop-ups.js";

/**
 * Páginas carregadas só quando abertas: a primeira tela baixa e executa menos JavaScript, o que pesa
 * muito em celular fraco. O servidor pré-carrega só os módulos importados acima (LojaAssets).
 */
const sobDemanda = (carregar, nome) => React.lazy(() => carregar().then(modulo => ({ default: modulo[nome] }), erro => {
  // A loja foi atualizada com a página aberta: a versão antiga dos arquivos saiu do ar. Recarrega uma vez.
  if (!sessionStorage.getItem("level-recarregou")) {
    sessionStorage.setItem("level-recarregou", "1");
    window.location.reload();
    return new Promise(() => {});
  }
  throw erro;
}));
sessionStorage.removeItem("level-recarregou");
const CatalogPage = sobDemanda(() => import("./catalog.js"), "CatalogPage");
const ProductDetailPage = sobDemanda(() => import("./product.js"), "ProductDetailPage");
const OffersPage = sobDemanda(() => import("./ofertas.js"), "OffersPage");
const HelpPage = sobDemanda(() => import("./ajuda.js"), "HelpPage");
const PrivacyPage = sobDemanda(() => import("./privacidade.js"), "PrivacyPage");
const CartPage = sobDemanda(() => import("./compra.js"), "CartPage");
const CompleteRegistration = sobDemanda(() => import("./compra.js"), "CompleteRegistration");
const CheckoutPage = sobDemanda(() => import("./checkout.js"), "CheckoutPage");
const OrdersPage = sobDemanda(() => import("./pedidos.js"), "OrdersPage");
const OrderDetailPage = sobDemanda(() => import("./pedidos.js"), "OrderDetailPage");
const PaymentResultPage = sobDemanda(() => import("./pedidos.js"), "PaymentResultPage");
const AccountLayout = sobDemanda(() => import("./conta.js"), "AccountLayout");
const AccountPage = sobDemanda(() => import("./conta.js"), "AccountPage");
const AddressPage = sobDemanda(() => import("./conta.js"), "AddressPage");
const ConfirmEmailPage = sobDemanda(() => import("./conta.js"), "ConfirmEmailPage");
const CarregandoPagina = html`<main className="lc-page lc-page-loading" aria-busy="true"></main>`;

const BUY_NOW_KEY = "level-commerce-buy-now";
const PAGE_TITLES = {
  "/": "", "/ofertas": "Ofertas", "/sacola": "Meu carrinho", "/checkout": "Finalizar compra", "/ajuda": "Central de ajuda", "/conta/correio": "Correio", "/comparar": "Comparar produtos",
  "/pedidos": "Minhas compras", "/pagamento/retorno": "Pagamento", "/perfil": "Meus dados", "/conta": "Minha conta",
  "/conta/favoritos": "Favoritos", "/conta/endereco": "Endereços", "/conta/digitais": "Produtos digitais", "/conta/vip": "Meu VIP",
  "/conta/beneficios": "Meu Baú", "/conta/privacidade": "Privacidade", "/confirmar-email": "Confirmar e-mail",
  "/passe": "Passe LEVEL", "/passe/missoes": "Missões", "/login": "Entrar", "/cadastro": "Criar conta",
  "/recuperar-senha": "Recuperar senha", "/redefinir-senha": "Nova senha",
};
/** null = a própria página define (produto e catálogo). */
const pageTitle = path => PAGE_TITLES[path] ?? (path.startsWith("/pedidos/") ? "Detalhes da compra"
  : /^\/(produto|catalogo)/.test(path) ? null : path.startsWith("/conta/bau/") ? "Entrega da recompensa" : "");
const PASS_GUIDE_INTERVAL = 5 * 60 * 1000;
const passGuideSeenAt = new Map();

function shouldShowPassGuide(accountId) {
  if (accountId == null) return false;
  const now = Date.now();
  const key = `level-commerce-pass-guide-${accountId}`;
  let previous = passGuideSeenAt.get(accountId) || 0;
  try { previous = Math.max(previous, Number(localStorage.getItem(key)) || 0); } catch {}
  if (previous <= now && now - previous < PASS_GUIDE_INTERVAL) return false;
  passGuideSeenAt.set(accountId, now);
  try { localStorage.setItem(key, String(now)); } catch {}
  return true;
}

function pendingReviewMissions(dashboard) {
  if (!dashboard) return [];
  return [...dashboard.missoesDiarias, ...dashboard.missoesSemanais, ...dashboard.missoesMensais]
    .filter(mission => mission.acao === "REVIEW_SUBMITTED" && !mission.concluida);
}

function useRoute() {
  const getRoute = () =>
    `${window.location.pathname}${window.location.search}${window.location.hash}`;
  const [route, setRoute] = useState(getRoute());

  useEffect(() => {
    const onChange = () => setRoute(getRoute());
    window.addEventListener("popstate", onChange);
    return () => window.removeEventListener("popstate", onChange);
  }, []);

  return route;
}

function claimPassReward(rewardId, produtoId) {
  return postJson(`/api/pass/rewards/${rewardId}/claim`, { produtoId });
}

function usePassOverview(auth) {
  const [state, setState] = useState(null);
  const account = auth.authenticated ? auth.id : "visitor";

  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    const request = auth.authenticated
      ? trackPassAction("CHECKIN").then(() => getJson("/api/pass/current"))
      : getJson("/api/pass/preview");
    request.then(data => {
      if (active) setState({ account, data, error: "" });
    }).catch(() => {
      if (active) setState({ account, data: null, error: "Não foi possível carregar o passe." });
    });
    return () => { active = false; };
  }, [auth.ready, auth.authenticated, account]);

  const data = state?.account === account ? state.data : null;
  return {
    pass: auth.authenticated ? data : null,
    levels: auth.authenticated ? data?.niveis : data,
    error: state?.account === account ? state.error : "",
    updatePass: update => setState(current => ({ ...current, data: update(current.data) })),
  };
}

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
  const maxXp = Math.max(1, ...history.map(entry => entry.xpGanho));

  return html`<div className="lc-profile-progress">
    <div className="lc-profile-progress-heading">
      <div><h2>Seu progresso</h2><p>${dashboard.temporadaNome} · ${dashboard.temporadaPeriodo}</p></div>
      <${AppLink} href="/passe" className="lc-btn lc-btn-primary">Abrir passe<//>
    </div>
    <dl className="lc-profile-metrics">
      <div><dt>XP na temporada</dt><dd>${dashboard.xpTotal}</dd></div>
      <div><dt>Nível atual</dt><dd>${dashboard.nivelAtual}<small> / ${dashboard.totalNiveis}</small></dd></div>
      <div><dt>Missões concluídas</dt><dd>${completed}</dd></div>
      <div><dt>Prêmios disponíveis</dt><dd>${rewards}</dd></div>
    </dl>
    <div className="lc-profile-level-progress">
      <strong>${dashboard.nivelAtual >= dashboard.totalNiveis ? "Último nível alcançado" : `Faltam ${dashboard.xpParaProximoNivel} XP para o próximo nível`}</strong>
      <progress aria-label="Progresso para o próximo nível" max=${dashboard.xpPorNivel}
        value=${Math.min(dashboard.xpNoNivelAtual, dashboard.xpPorNivel)}></progress>
      <${AppLink} href="/passe/missoes">Ver missões →<//>
    </div>
    <section className="lc-profile-history" aria-labelledby="profile-xp-title">
      <h2 id="profile-xp-title">Últimos ganhos de XP</h2>
      ${history.length === 0 ? html`<p>Seu histórico aparece quando você ganha XP.</p>`
        : html`<ul>${history.map((entry, index) => html`<li key=${index}>
            <div><strong>${entry.descricao}</strong><small>${entry.criadoEm}</small></div>
            <div className="lc-profile-xp-track" aria-hidden="true"><span style=${{width: `${entry.xpGanho / maxXp * 100}%`}}></span></div>
            <strong>${entry.xpGanho > 0 ? "+" : ""}${entry.xpGanho} XP</strong>
          </li>`)}</ul>`}
    </section>
    <${EventBadges} getJson=${getJson} />
  </div>`;
}

function ProfilePage({ auth, route, onAuthRefresh, notify }) {
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ nome: "", senha: "" });
  const [message, setMessage] = useState("");
  const [saving, setSaving] = useState(false);
  const tab = parseRoute(route).params.get("aba");
  const active = ["progresso", "seguranca"].includes(tab) ? tab : "conta";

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
    <header className="lc-account-head"><h1>${active === "progresso" ? "Progresso e XP" : active === "seguranca" ? "Segurança" : "Meu perfil"}</h1>
      ${active === "conta" ? html`<p>Seus dados de cadastro.</p>` : active === "seguranca" ? html`<p>Trocar a senha encerra a conta nos outros aparelhos.</p>` : null}</header>
    ${message && (!profile || active !== "progresso") ? html`<p className="lc-form-notice error" role="alert">${message}</p>` : null}
    ${!profile ? !message ? html`<p role="status">Carregando perfil…</p>` : null
      : active === "progresso" ? html`<${ProfileProgress} />`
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
        ${active === "conta" && !profile.cadastroCompleto ? html`<${CompleteRegistration} askCpf=${!profile.cpfMascarado}
          intro=${profile.cpfMascarado ? null : "Sua conta foi criada antes da exigência de CPF. Complete para poder comprar."}
          onDone=${() => { getJson("/api/account/profile").then(setProfile); onAuthRefresh(); notify("Cadastro completo"); }} />` : null}`}
  </main>`;
}

const rewardExamples = [
  "Notebook", "Monitor", "Fone sem fio", "Caixa de som", "Tênis", "Relógio",
  "Garrafa térmica", "Kit para setup", "Mochila", "Acessório para jogos",
];

function RewardHighlights({ products, target }) {
  const highlights = rewardExamples.map((label, index) => ({
    label: products[index]?.nome || label,
    image: products[index]?.imagemUrl || (index % 2 ? "/app/level-free.webp" : "/app/level-premium.webp"),
  }));
  const rows = [highlights.slice(0, 4), highlights.slice(4, 7), highlights.slice(7)];
  return html`<section className="lc-reward-highlights" aria-label="Vitrine ilustrativa de prêmios">
    ${rows.map((row, index) => html`<div key=${index} className="lc-reward-highlights-row">
      <div className="lc-reward-highlights-track" data-direction=${index === 1 ? "left" : "right"}>
        ${[false, true].map(copy => html`<div className="lc-reward-highlight-set" key=${String(copy)}
          aria-hidden=${copy ? "true" : undefined}>
          ${row.map(({ image, label }, itemIndex) => html`<a href=${target} className="lc-reward-highlight"
            key=${itemIndex} tabIndex=${copy ? -1 : undefined} aria-label=${`${label} · Ver passe`}>
            <img src=${image} alt="" decoding="async" onError=${event => {
              if (!event.currentTarget.src.endsWith("/app/level-free.webp")) event.currentTarget.src = "/app/level-free.webp";
            }} />
            <strong>${label}</strong>
          </a>`)}
        </div>`)}
      </div>
    </div>`)}
  </section>`;
}

function PassPage({ auth, route, notify, notifyGain, products }) {
  const overview = usePassOverview(auth);
  const { pass, levels } = overview;
  const showEvents = route.endsWith("#eventos");
  const trailReady = Boolean(levels?.length);
  useEffect(() => {
    if (showEvents) document.getElementById("eventos")?.scrollIntoView();
  }, [showEvents, trailReady]);
  const guided = useRef(false);
  const [showIntro, setShowIntro] = useState(false);

  useEffect(() => {
    if (!auth.ready) return;
    const key = `level-commerce-pass-intro-${auth.id ?? "visitor"}`;
    try {
      if (localStorage.getItem(key)) return;
      localStorage.setItem(key, "seen");
    } catch {}
    setShowIntro(true);
  }, [auth.ready, auth.id]);

  useEffect(() => {
    if (!pass || guided.current) return;
    guided.current = true;
    if (!shouldShowPassGuide(auth.id)) return;
    if (pass.niveis.some(reward => reward.disponivelParaResgate && !reward.resgatado)) {
      notify("Você tem prêmios para resgatar", "Veja os níveis liberados na trilha.");
    } else if (pass.xpParaProximoNivel > 0) {
      const xp = pass.xpParaProximoNivel;
      notify(`${xp === 1 ? "Falta" : "Faltam"} ${xp} XP para o próximo nível`, "Veja as missões disponíveis.");
    } else {
      notify("Você alcançou o último nível", "Confira as recompensas da temporada.");
    }
  }, [pass, notify, auth.id]);
  return html`<main className="lc-level-pass">
    <header className="lc-rewards-banner lc-level-pass-header">
      <div className="lc-page lc-rewards-banner-content">
        <div className="lc-pass-banner-copy">
          <span className="lc-eyebrow">LEVEL REWARDS</span>
          <h1>Passe LEVEL</h1>
          ${pass ? html`<p className="lc-pass-season">${pass.temporadaNome} <span>· ${pass.temporadaPeriodo}</span></p>`
            : html`<p>Suba de nível com suas compras e missões e desbloqueie recompensas na temporada.</p>`}
          ${pass ? html`<div className="lc-level-pass-progress">
            <div>
              <strong>Nível ${pass.nivelAtual} de ${pass.totalNiveis} <span>· ${pass.xpTotal} XP</span></strong>
              <progress aria-label="Progresso para o próximo nível" value=${Math.min(pass.xpNoNivelAtual, pass.xpPorNivel)}
                max=${pass.xpPorNivel}></progress>
              <small>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `${pass.xpParaProximoNivel} XP para o próximo nível`}</small>
            </div>
            <${AppLink} href="/passe/missoes" className="lc-btn lc-btn-primary">Ver missões<//>
          </div>` : auth.ready && !auth.authenticated
            ? html`<${AppLink} href=${buildLoginUrl("/passe")} className="lc-btn lc-btn-primary">Entrar para ver meu passe<//>`
            : null}
        </div>
        <${RewardHighlights} products=${products} target="#trilha-do-passe" />
      </div>
    </header>
    ${showIntro ? html`<div className="lc-page lc-rewards-content">
    ${showIntro ? html`<aside className="lc-pass-intro" aria-label="Como subir de nível">
      <p>Suba de nível com compras, missões e eventos para liberar recompensas.</p>
      <${AppLink} href="/passe/missoes">Ver missões<//>
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setShowIntro(false)}>Entendi</button>
    </aside>` : null}
    </div>` : null}
    <${RewardTrail} auth=${auth} overview=${overview} notifyGain=${notifyGain} standalone />
    <${PassEvents} auth=${auth} getJson=${getJson} postJson=${postJson}
      notify=${(title, text) => notifyGain(title, text, "prize")} />
    ${products.length ? html`<div className="lc-page lc-pass-products">
      <${ProductShelf} title="Produtos da loja" products=${products} />
    </div>` : null}
  </main>`;
}

function RewardTrail({ auth, overview, notifyGain, standalone = false }) {
  const [choices, setChoices] = useState({});
  const [claimedItem, setClaimedItem] = useState(null);
  const { pass, levels } = overview;
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState("");
  const track = useRef(null);
  async function claim(reward) {
    if (busy !== null || !reward.disponivelParaResgate) return;
    setBusy(reward.recompensaId);
    setError("");
    try {
      const result = await claimPassReward(reward.recompensaId, choices[reward.recompensaId]
        || (reward.opcoes?.length === 1 ? reward.opcoes[0].produtoId : null));
      setClaimedItem(result.itemBauId);
      notifyGain("Recompensa recebida", result.titulo, "prize");
      overview.updatePass(current => ({ ...current, niveis: current.niveis.map(item =>
        item.recompensaId === reward.recompensaId
          ? { ...item, resgatado: true, disponivelParaResgate: false }
          : item
      ) }));
    } catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin();
      else setError(failure.message || "Não foi possível atualizar o passe.");
    } finally {
      setBusy(null);
    }
  }

  async function buyPremium() {
    if (busy !== null) return;
    setBusy("premium");
    setError("");
    try {
      const response = await postJson("/api/pass/premium", {});
      window.location.assign(response.redirectUrl);
    } catch (failure) {
      setError(failure.message || "Não foi possível iniciar a compra do passe.");
      setBusy(null);
    }
  }

  const rewardCell = (reward, premium) => {
    if (!reward || reward.premium !== premium) return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} empty`} aria-hidden="true">—</div>`;
    const available = reward.disponivelParaResgate && !reward.resgatado;
    const blockedReason = premium && !pass?.premiumAtivo ? "Requer Premium" : `Requer ${reward.xpNecessario} XP`;
    return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} ${available ? "available" : ""}`}>
      <span>${reward.tipoDigital}</span>
      <strong title=${reward.descricao}>${reward.titulo}</strong>
      ${reward.opcoes?.length && !reward.resgatado ? html`<select aria-label=${`Escolher prêmio do nível ${reward.nivel}`}
        value=${choices[reward.recompensaId] || (reward.opcoes.length === 1 ? reward.opcoes[0].produtoId : "")}
        onChange=${e => setChoices(current => ({ ...current, [reward.recompensaId]: Number(e.target.value) }))}>
        ${reward.opcoes.length > 1 ? html`<option value="">Escolha seu prêmio</option>` : null}
        ${reward.opcoes.map(option => html`<option key=${option.produtoId} value=${option.produtoId}
          disabled=${!option.disponivel}>${option.nome}${option.disponivel ? "" : " · indisponível"}</option>`)}
      </select>` : null}
      <button type="button" className=${`lc-reward-state ${available ? "available" : reward.resgatado ? "received" : "locked"}`}
        disabled=${!available || busy !== null} aria-label=${`${available ? "Receber" : reward.resgatado ? "Recebido" : "Bloqueado"} · nível ${reward.nivel} · ${reward.titulo}${!available && !reward.resgatado ? ` · ${blockedReason}` : ""}`}
        onClick=${() => claim(reward)}>
        ${busy === reward.recompensaId ? "Recebendo…" : available ? "Receber" : reward.resgatado ? "Recebido" : "Bloqueado"}
      </button>
      ${!available && !reward.resgatado ? html`<small>${blockedReason}</small>` : null}
    </div>`;
  };

  const premiumAccess = html`<div className=${`lc-premium-access ${pass?.premiumAtivo ? "active" : "locked"}`}>
    <span className="lc-premium-badge"><${Icon} name=${pass?.premiumAtivo ? "shield" : "lock"} /></span>
    <div><strong>${pass?.premiumAtivo ? "Premium ativo" : "Trilha Premium bloqueada"}</strong>
      <small>${pass?.premiumAtivo ? `Acesso até ${new Date(pass.premiumValidoAte).toLocaleDateString("pt-BR")}`
        : pass && !auth.ambienteLocal ? "O Passe Premium chega em breve. Por enquanto, aproveite a trilha gratuita."
        : pass ? `${currency(pass.precoPremium)} nesta temporada · ${pass.temporadaPeriodo} · ativação de teste`
          : "Entre para acompanhar a trilha e resgatar prêmios."}</small></div>
    ${!pass ? html`<${AppLink} href=${buildLoginUrl()} className="lc-btn lc-btn-primary">Entrar<//>`
      : !pass.premiumAtivo && auth.ambienteLocal ? html`<button type="button" className="lc-btn lc-btn-primary"
        disabled=${busy !== null} onClick=${buyPremium}>Liberar Premium</button>` : null}
  </div>`;

  return html`<section id="trilha-do-passe" className=${`lc-level-trail ${standalone ? "lc-page" : ""}`} aria-label=${standalone ? undefined : "Trilha de recompensas"}
    aria-labelledby=${standalone ? "level-trail-title" : undefined}>
      ${standalone ? html`<div className="lc-level-trail-heading">
        <div><h2 id="level-trail-title">Trilha de recompensas</h2>
          <p>Os prêmios de cada trilha liberam conforme você alcança os níveis.</p></div>
      </div>` : null}
      ${claimedItem ? html`<div className="lc-form-notice" role="status">Prêmio guardado no Baú.
        <${AppLink} href=${`/conta/bau/${claimedItem}/entrega`}>Receber agora →<//>
        <${AppLink} href="/conta/beneficios">Ver Baú<//></div>` : null}
      ${standalone && pass ? html`<p>Compra única válida na temporada ${pass.temporadaPeriodo}. O progresso encerra com a temporada.</p>` : null}
      ${error || overview.error ? html`<p className="lc-form-notice error" role="alert">${error || overview.error}</p>` : null}
      ${!levels ? !overview.error ? html`<p role="status">Carregando temporada…</p>` : null : html`
      ${standalone && pass?.premiumAtivo ? premiumAccess : null}
      ${pass && !pass.premiumAtivo && auth.ambienteLocal ? html`<div className="lc-pass-terms">
        <p>Compra do Premium válida nesta temporada. Bônus VIP seguem as regras atuais; reembolso integral revoga o Premium e reverte os bônus vinculados.</p>
        <p className="lc-pass-xp-rule"><strong>Importante:</strong> o XP de cada compra entra na temporada do mês em que o pagamento é aprovado, não no mês do pedido. Um Pix pago depois da virada do mês conta para a temporada seguinte.</p>
      </div>` : null}
      <div className="lc-rail-toolbar">
        ${standalone ? html`<span>Deslize a trilha para explorar os níveis.</span>` : null}
        <div>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Níveis anteriores" onClick=${() => moveCarousel(track.current, -1)}>←</button>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Próximos níveis" onClick=${() => moveCarousel(track.current, 1)}>→</button>
        </div>
      </div>
      <div className=${`lc-rail ${pass?.premiumAtivo ? "" : "lc-rail-locked"}`}>
        ${!pass?.premiumAtivo ? html`<div className="lc-premium-overlay">${premiumAccess}</div>` : null}
        <div className="lc-rail-labels" aria-hidden="true"><strong className="premium">Premium</strong><span>Nível</span><strong className="free">Gratuito</strong></div>
        <div className="lc-rail-track" ref=${track} tabIndex="0" role="region" aria-label="Níveis e recompensas do passe">
          ${[...new Set(levels.map(r => r.nivel))].map(nivel => html`
            <div className=${`lc-rail-level ${levels.some(r => r.nivel === nivel && r.desbloqueado) ? "unlocked" : ""}`} key=${nivel} aria-label=${`Nível ${nivel}`}>
              ${rewardCell(levels.find(r => r.nivel === nivel && r.premium), true)}
              <span className="lc-rail-node" aria-current=${nivel === pass?.nivelAtual ? "step" : undefined}>${nivel}</span>
              ${rewardCell(levels.find(r => r.nivel === nivel && !r.premium), false)}
            </div>`)}
        </div>
      </div>
      `}
      ${standalone && pass?.historico.length ? html`<details className="lc-pass-xp-history">
        <summary>Últimos ganhos de XP</summary>
        ${pass.historico.map((item, index) => html`<div className="lc-summary-line" key=${index}>
          <span>${item.descricao}</span><strong>+${item.xpGanho} XP</strong>
        </div>`)}
      </details>` : null}
      ${standalone && pass && !pass.premiumAtivo ? html`<p className="lc-pass-footnote"><small>XP de compras conta na temporada do mês em que o pagamento é aprovado.</small></p>` : null}
  </section>`;
}

function BauItems() {
  const [items, setItems] = useState([]);
  const [error, setError] = useState("");
  useEffect(() => {
    getJson("/api/account/bau").then(setItems).catch(() => setError("Não foi possível carregar o Baú."));
  }, []);
  return html`<section className="lc-bau-list" aria-label="Itens guardados no Baú">
    ${error ? html`<p role="alert">${error}</p>` : null}
    ${items.map(item => html`<article key=${item.id} className="lc-bau-item">
      ${item.imagem ? html`<img src=${item.imagem} alt="" loading="lazy" />` : html`<span aria-hidden="true">✦</span>`}
      <div><h2>${item.titulo}</h2><p>${item.fisico ? "Produto e entrega gratuitos" : "Selo da sua coleção VIP"}</p>
      ${item.podeSolicitar ? html`<${AppLink} className="lc-btn lc-btn-primary" href=${`/conta/bau/${item.id}/entrega`}>Solicitar entrega<//>`
        : item.pedidoId ? html`<${AppLink} href=${`/pedidos/${item.pedidoId}`}>Acompanhar pedido · ${item.estado}<//>`
        : html`<span>Na coleção</span>`}
      </div></article>`)}
  </section>`;
}

function RewardDeliveryPage({ id, auth }) {
  const [item, setItem] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [address, setAddress] = useState({});
  useEffect(() => {
    if (!auth.authenticated) return;
    getJson("/api/account/bau").then(items => {
      const found = items.find(i => String(i.id) === id);
      if (!found) throw new Error("Recompensa não encontrada.");
      setItem(found);
    }).catch(e => setError(e.message));
  }, [id, auth.authenticated]);
  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      const result = await postJson(`/api/account/bau/${id}/entrega`, address);
      window.location.assign(`/pedidos/${result.pedidoId}`);
    } catch (e) {
      setError(e.message || "Não foi possível solicitar a entrega.");
      setBusy(false);
    }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Receber recompensa</h1>
    <${AppLink} href="/conta/beneficios">Voltar ao Baú<//></div>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar<//>`
      : item ? html`<section className="lc-checkout-card"><h2>${item.titulo}</h2>
      <p>Produto R$ 0,00 · Frete R$ 0,00 · Total R$ 0,00</p>
      ${!item.podeSolicitar ? html`<${AppLink} href=${`/pedidos/${item.pedidoId}`}>Ver pedido de entrega<//>`
      : html`<form onSubmit=${submit} className="lc-reward-address">
        ${[["nomeDestinatario", "Destinatário", 120], ["telefoneContato", "Telefone", 20],
          ["cep", "CEP", 9], ["logradouro", "Endereço", 160], ["numero", "Número", 20],
          ["complemento", "Complemento", 80], ["bairro", "Bairro", 80],
          ["cidade", "Cidade", 80], ["uf", "Estado (UF)", 2]].map(([name, label, max]) => html`
          <label key=${name}>${label}<input name=${name} required=${name !== "complemento"} maxLength=${max}
            value=${address[name] || ""} onChange=${e => setAddress(a => ({ ...a, [name]: e.target.value }))} /></label>`)}
        <button className="lc-btn lc-btn-primary" disabled=${busy}>${busy ? "Confirmando…" : "Confirmar entrega gratuita"}</button>
      </form>`}</section>` : html`<p role="status">Carregando recompensa…</p>`}
  </main>`;
}

function VipPage({ auth }) {
  const [vip, setVip] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(null);
  const refresh = () => getJson("/api/account/vip").then(setVip);
  useEffect(() => {
    if (auth.authenticated) refresh().catch(() => setError("Não foi possível carregar seu VIP."));
  }, [auth.authenticated]);
  async function claim(id) {
    if (busy !== null) return;
    setBusy(id);
    setError("");
    try {
      await postJson(`/api/account/vip/${id}/claim`, {});
      await refresh();
    } catch (e) { setError(e.message || "Não foi possível resgatar."); }
    finally { setBusy(null); }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Meu VIP</h1>
    <${AppLink} href="/conta/beneficios">Meu Baú →<//></div>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar para ver meu VIP<//>`
      : vip ? html`<section className="lc-vip-overview"><h2>${vip.nivel}</h2><strong>${vip.pontos} pontos VIP</strong>
        <p>Compras, passe, missões e eventos ajudam você a progredir.</p>
        <p>${vip.expirado ? "Seu progresso expirou por inatividade. Participe novamente para recomeçar."
          : vip.validade ? `Mantenha sua atividade até ${new Date(vip.validade).toLocaleDateString("pt-BR")}.`
          : `O progresso expira após ${vip.diasInatividade} dias sem atividade elegível.`}</p>
        </section>
        <section className="lc-vip-levels" aria-label="Níveis VIP">
          ${vip.niveis.map(n => html`<article key=${n.id}><div><h2>${n.nome}</h2>
            <p>${n.pontos} pontos · ${n.premio}</p></div>
            <button className="lc-btn lc-btn-primary" disabled=${!n.disponivel || busy !== null}
              onClick=${() => claim(n.id)}>${n.resgatado ? "Recebido" : n.disponivel ? "Receber" : "Bloqueado"}</button></article>`)}
        </section>
        <h2>Histórico de pontos</h2>
        ${vip.historico.map((h, index) => html`<div key=${index} className="lc-summary-line">
          <span>${h.origem.startsWith("COMPRA") ? "Compra aprovada" : h.origem.startsWith("MISSAO") ? "Missão concluída"
            : h.origem.startsWith("EVENTO") ? "Evento" : "Bônus do passe"}</span><strong>+${h.pontos} pontos</strong></div>`)}
      ` : html`<p role="status">Carregando VIP…</p>`}
  </main>`;
}


function DigitalProductsPage({ auth }) {
  const [items, setItems] = useState(null);
  const [error, setError] = useState("");
  const [codes, setCodes] = useState({});
  const [busy, setBusy] = useState(null);
  useEffect(() => {
    let active = true;
    setItems(null); setCodes({});
    if (auth.authenticated) getJson("/api/account/digitais").then(data => { if(active) setItems(data); })
      .catch(() => { if(active) setError("Não foi possível carregar seus produtos digitais."); });
    return () => { active = false; };
  }, [auth.authenticated]);
  async function reveal(id) {
    if (busy !== null) return;
    setBusy(id); setError("");
    try { const data = await postJson(`/api/account/digitais/${id}/codigo`, {}); setCodes(old => ({...old, [id]:data.codigo})); }
    catch(e) { setError(e.message || "Código indisponível."); }
    finally { setBusy(null); }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Meus produtos digitais</h1><${AppLink} href="/conta">Minha conta<//></div>
    <p>Seus arquivos e códigos ficam disponíveis após a aprovação do pagamento.</p>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar para acessar<//>` : items ?
      items.length ? html`<section className="lc-digital-list" aria-label="Compras digitais">${items.map(item => html`<article key=${item.id}>
        <div><h2>${item.titulo}</h2><${AppLink} href=${`/pedidos/${item.pedidoId}`}>Ver pedido #${item.pedidoId}<//>
        <p>${item.estado === "LIBERADO" ? "Disponível" : item.estado === "PENDENTE" ? "Aguardando pagamento" : "Acesso revogado"} · ${item.modo === "ARQUIVO" ? "Download" : "Código / licença"}</p></div>
        ${item.estado === "LIBERADO" ? item.modo === "ARQUIVO" ? html`<a className="lc-btn lc-btn-primary" href=${`/api/account/digitais/${item.id}/arquivo`}>Baixar arquivo</a>` : html`<button className="lc-btn lc-btn-primary" disabled=${busy !== null} onClick=${() => reveal(item.id)}>Ver código</button>` : null}
        ${codes[item.id] ? html`<code className="lc-digital-code">${codes[item.id]}</code>` : null}
      </article>`)}</section>` : html`<p>Você ainda não possui compras digitais. <${AppLink} href="/catalogo">Explorar produtos<//></p>`
      : html`<p role="status">Carregando produtos…</p>`}
  </main>`;
}

function BenefitsPage({ auth, onAuthRefresh, notify }) {
  const [collection, setCollection] = useState(null);
  const [error, setError] = useState("");
  const [applying, setApplying] = useState(null);
  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    getJson("/api/pass/rewards").then(data => { if (active) setCollection(data); })
      .catch(() => { if (active) setError("Não foi possível carregar seus benefícios."); });
    return () => { active = false; };
  }, [auth.authenticated]);

  async function apply(reward) {
    if (applying !== null) return;
    setApplying(reward.id);
    setError("");
    try {
      await postJson(`/api/pass/rewards/${reward.id}/apply`, {});
      onAuthRefresh();
      notify("Benefício aplicado", reward.titulo);
    } catch (failure) {
      setError(failure.message || "Não foi possível aplicar o benefício.");
    } finally {
      setApplying(null);
    }
  }

  return html`<main className="lc-page">
    <div className="lc-section-header">
      <h1>Meu Baú</h1><${AppLink} href="/conta">Voltar à conta<//>
    </div>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${auth.ready && !auth.authenticated ? html`<${AppLink} href=${buildLoginUrl("/conta/beneficios")}
      className="lc-btn lc-btn-primary">Entrar para ver meus benefícios<//>` : null}
    ${auth.authenticated && !collection && !error ? html`<p role="status">Carregando benefícios…</p>` : null}
    ${auth.authenticated ? html`<${BauItems} />` : null}
    ${auth.authenticated && collection ? html`<section className="lc-checkout-card lc-benefit-list">
      ${collection.length === 0 ? html`<p>Você ainda não tem benefícios resgatados.</p><${AppLink} href="/passe">Ver passe →<//>` : null}
      ${collection.filter(reward => reward.tipo !== "Fisico").map(reward => html`<div key=${reward.id} className="lc-summary-line">
        <strong>${reward.titulo} · ${reward.tipo}</strong>
        ${!reward.ativo ? html`<span>Indisponível</span>`
          : reward.tipo === "Cupom" ? html`<span>
            <code>${reward.usado ? "Utilizado / reservado" : reward.codigo}</code>
            · ${currency(reward.valor)} em produtos a partir de ${currency(reward.minimo)} · até ${reward.validade}
          </span>`
          : ["Tema", "Avatar", "Badge"].includes(reward.tipo)
            ? html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${applying !== null}
                onClick=${() => apply(reward)}>${applying === reward.id ? "Aplicando…" : "Aplicar benefício"}</button>`
            : html`<a href=${`/api/pass/rewards/${reward.id}/download`}>Baixar benefício</a>`}
      </div>`)}
    </section>` : null}
  </main>`;
}

function MissionProductShelf({ dashboard, demoProducts }) {
  const reviewMissions = pendingReviewMissions(dashboard);
  const reviews = dashboard?.produtosParaAvaliar || [];
  const demos = demoProducts.filter(product => !reviews.some(review => review.id === product.id))
    .slice(0, 2);
  if (!reviews.length && !demos.length) return null;

  const items = [
    ...reviews.map(product => ({ product, label: reviewMissionLabel(reviewMissions), review: true })),
    ...demos.map(product => ({ product, label: "XP extra · exemplo", review: false })),
  ];
  return html`<section className="lc-mission-products" aria-labelledby="mission-products">
    <h2 id="mission-products">Produtos e missões</h2>
    <div className="lc-mission-product-grid">
      ${items.map(({ product, label, review }) => html`<${ProductCard} key=${product.id}
        product=${product} badge=${label} href=${`/produto/${product.id}${review ? "?avaliar=1" : ""}`} />`)}
    </div>
  </section>`;
}

function PassMissionsPage({ auth, demoProducts }) {
  const [dashboard, setDashboard] = useState(null);
  const [events, setEvents] = useState([]);
  const [selected, setSelected] = useState(0);
  const [error, setError] = useState("");
  const tabs = ["Diárias", "Semanais", "Mensais", "Especiais", "Premium"];

  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    const request = auth.authenticated
      ? trackPassAction("CHECKIN").then(() => getJson("/api/pass/current"))
      : getJson("/api/pass/missions/preview");
    request
      .then(data => { if (active) setDashboard(data); })
      .catch(failure => {
        if (!active) return;
        if (failure.code === "AUTH_REQUIRED") requireLogin("/passe/missoes");
        else setError("Não foi possível carregar as missões.");
      });
    return () => { active = false; };
  }, [auth.authenticated, auth.ready]);

  useEffect(() => {
    getJson("/api/events")
      .then(data => setEvents(data.filter(event => event.estado !== "Encerrado").slice(0, 4)))
      .catch(() => {});
  }, []);

  const missionGroups = dashboard ? [dashboard.missoesDiarias, dashboard.missoesSemanais, dashboard.missoesMensais] : [];
  const allMissions = missionGroups.flat();
  const missions = selected === 4 ? allMissions.filter(m => m.premium)
    : selected === 3 ? allMissions.filter(m => m.especial && !m.premium)
    : (missionGroups[selected] || []).filter(m => !m.premium && !m.especial);
  return html`<main className="lc-missions-page">
    <header className="lc-rewards-banner lc-missions-banner">
      <div className="lc-page lc-rewards-banner-content">
        <span className="lc-eyebrow">LEVEL REWARDS</span>
        <h1>Missões do passe</h1>
        <p>Escolha uma missão, acompanhe o progresso e ganhe XP.</p>
        <${AppLink} href="/passe" className="lc-btn lc-btn-primary">Ver passe mensal<//>
      </div>
    </header>
    <div className="lc-page lc-rewards-content">
    ${auth.ready && !auth.authenticated ? html`<p><${AppLink} href=${buildLoginUrl("/passe/missoes")}
      className="lc-btn lc-btn-primary">Entrar para ver minhas missões<//></p>` : null}
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    <div className="lc-mission-tabs" role="tablist" aria-label="Tipos de missão">
      ${tabs.map((label, index) => html`<button key=${label} type="button" role="tab"
        id=${`mission-tab-${index}`} aria-controls="mission-panel" aria-selected=${selected === index}
        tabIndex=${selected === index ? 0 : -1}
        onClick=${() => setSelected(index)}
        onKeyDown=${event => {
          const delta = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
          if (!delta) return;
          event.preventDefault();
          const next = (index + delta + tabs.length) % tabs.length;
          setSelected(next);
          event.currentTarget.parentElement.querySelectorAll("button")[next].focus();
        }}>${label}</button>`)}
    </div>
    <section id="mission-panel" className="lc-mission-panel" role="tabpanel" aria-labelledby=${`mission-tab-${selected}`}>
      ${selected === 3 && missions.length === 0 ? html`
        <div className="lc-missions-grid">
          ${events.map(event => html`<article key=${event.id} className="lc-mission-row">
            <div><h2>${event.titulo}</h2><p>${event.descricao}</p></div>
            <div className="lc-mission-meta"><strong>${event.estado}</strong>
              <${AppLink} href="/passe#eventos" className="lc-btn lc-btn-ghost lc-mission-cta">Ver evento<//></div>
          </article>`)}
        </div>
        ${events.length === 0 ? html`<p className="lc-muted">Nenhuma missão especial disponível no momento.</p>` : null}`

        : !dashboard ? !error ? html`<p role="status">Carregando missões…</p>` : null
        : html`<div className="lc-missions-grid">
          ${(missions || []).map(mission => html`<article key=${mission.id} className="lc-mission-row">
            <div><h2>${mission.titulo}${mission.premium ? " · Premium" : ""}</h2><p>${mission.descricao}</p>
              <progress aria-label=${`Progresso de ${mission.titulo}`} value=${mission.progressoAtual}
                max=${mission.metaValor}></progress>
              <small>${mission.especial ? "Termina" : "Renova"} em ${mission.resetaEm}</small>
            </div>
            <div className="lc-mission-meta">
              <strong>+${mission.xpRecompensa} XP</strong>
              <span>${mission.concluida ? "Concluída" : `${mission.progressoAtual}/${mission.metaValor}`}</span>
              ${mission.premium && !dashboard.premiumAtivo ? html`<span>🔒 Requer Premium</span>`
                : !mission.concluida && mission.ctaHref ? html`<${AppLink} href=${mission.ctaHref}
                className="lc-btn lc-btn-ghost lc-mission-cta">${mission.ctaLabel}<//>`
                : !mission.concluida && mission.ctaLabel ? html`<small>${mission.ctaLabel}</small>` : null}
            </div>
          </article>`)}
        </div>`}
    </section>
    <${MissionProductShelf} dashboard=${dashboard} demoProducts=${demoProducts} />
    </div>
  </main>`;
}

function HomeTrail({ auth, notifyGain }) {
  return html`<${RewardTrail} auth=${auth} overview=${usePassOverview(auth)} notifyGain=${notifyGain} />`;
}

/** Páginas com produtos e a conta: fundo claro (claro.css). */
const LIGHT_PAGES = /^\/($|catalogo|produtos?(\/|$)|ofertas|comparar|sacola|checkout|pagamento|pedidos|conta(\/|$)|perfil)/;

function App() {
  const route = useRoute();
  const { path } = parseRoute(route);
  usePageTitle(pageTitle(path));
    const [cartCoupon, setCartCoupon] = useState("");
  const [immediateItem, setImmediateItem] = useState(() => readStorage(BUY_NOW_KEY, null, sessionStorage));
  const immediateCheckout = parseRoute(route).params.get("modo") === "imediato";
  const clearImmediateCheckout = () => {
    sessionStorage.removeItem(BUY_NOW_KEY);
    setImmediateItem(null);
  };
  const [homeData, setHomeData] = useState(null);
  const [auth, setAuth] = useState({ authenticated: false, ready: false });
  const cart = useCart(auth);
  const [addresses, setAddresses] = useState([]);
  const address = addresses.find(item => item.principal) || null;
  const [notice, setNotice] = useState(null);
  const [gains, setGains] = useState([]);
  const gainSerial = useRef(0);
  const gainCursor = useRef(new Map());
  const dismissGain = useMemo(() => id => setGains(items => items.filter(item => item.id !== id)), []);
  const [notificationBox, setNotificationBox] = useState(null);
  const toastTimer = useRef(null);
  const authPageTypes = {
    "/login": "login", "/cadastro": "register",
    "/recuperar-senha": "forgot", "/redefinir-senha": "reset",
  };
  const authPageType = authPageTypes[path];

  const refreshAuth = () => {
    getJson("/api/auth/me").then((data) => {
      setAuth({ ...data, ready: true });
      document.body.dataset.tema = data.tema || "padrao";
    }).catch(() => setAuth({ authenticated: false, ready: true, failed: true }));
  };

  const refreshNotifications = () => {
    if (auth.authenticated)
      getJson("/api/account/notifications").then(setNotificationBox).catch(() => {});
  };

  const notify = (title, text = "", error = false, kind, href, undo) => {
    const time = href || undo ? 8000 : 4500;
    setNotice({ key: Date.now(), time, title, text, error, kind, href, undo });
    window.clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setNotice(null), time);
    if (kind !== "mission") refreshNotifications();
  };

  const readNotifications = id => postJson(`/api/account/notifications/read/${id}`, {})
    .then(refreshNotifications).catch(() => notify("Não foi possível marcar as notificações", "", true));

  const notifyGain = (title, text, kind) => {
    const item = { id: `gain-${++gainSerial.current}`, title, text, kind };
    setGains(items => [...items, item]);
    refreshNotifications();
  };

  useEffect(() => {
    if (!auth.authenticated || !notificationBox?.itens?.length) return;
    const key = `level-commerce-xp-cursor-${auth.id}`;
    const previous = Math.max(gainCursor.current.get(key) || 0, readStorage(key, 0));
    const latest = Math.max(previous, ...notificationBox.itens.map(item => item.id));
    if (latest === previous) return;
    gainCursor.current.set(key, latest);
    try { localStorage.setItem(key, String(latest)); } catch {}
    const updates = notificationBox.itens
      .filter(item => item.id > previous && !item.lida && item.titulo === "XP recebido")
      .reverse()
      .map(item => ({ id: `xp-${item.id}`, title: item.titulo, text: item.mensagem, kind: "xp" }));
    if (updates.length) setGains(items => [...items, ...updates]);
  }, [auth.id, auth.authenticated, notificationBox]);

  useEffect(() => {
    refreshAuth();
    return () => window.clearTimeout(toastTimer.current);
  }, []);
  useEffect(() => {
    if (!authPageType && !homeData) getJson("/api/store/home").then(setHomeData).catch(() => {});
  }, [authPageType, homeData]);
  useEffect(() => {
    if (!auth.authenticated) return;
    refreshNotifications();
    const interval = window.setInterval(refreshNotifications, path.startsWith("/pedidos/") ? 10_000 : 45_000);
    window.addEventListener("level-pass-action", refreshNotifications);
    return () => {
      window.clearInterval(interval);
      window.removeEventListener("level-pass-action", refreshNotifications);
    };
  }, [auth.authenticated, path]);

  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    getJson("/api/account/addresses").then(data => { if (active) setAddresses(data); }).catch(() => {});
    return () => { active = false; };
  }, [auth.authenticated]);

  useEffect(() => { loadFavorites(auth); }, [auth.ready, auth.authenticated, auth.id]);
  useEffect(() => {
    const onNotice = event => notify(event.detail.title, event.detail.text, event.detail.error);
    window.addEventListener("level-notice", onNotice);
    return () => window.removeEventListener("level-notice", onNotice);
  });

  /** {@code quiet}: quem chama avisa uma vez só (compre junto). */
  const addToCartWithTracking = (product, quantity = 1, quiet = false) => {
    const existing = cart.items.find(item => item.id === product.id)?.quantity || 0;
    if (quantity < 1 || existing + quantity > product.estoque) {
      notify("Limite de estoque atingido", product.nome, true);
      return false;
    }
    cart.addItem(product, quantity);
    trackPassAction("ADD_TO_CART", 1, `cart-${product.id}`);
    if (!quiet) notify("Adicionado ao carrinho", product.nome);
    return true;
  };

  const buyNow = (product, quantity = 1) => {
    if (quantity < 1 || quantity > product.estoque) return;
    const item = cartItem(product, quantity);
    sessionStorage.setItem(BUY_NOW_KEY, JSON.stringify(item));
    setImmediateItem(item);
    trackPassAction("ADD_TO_CART", 1, `buy-now-${product.id}`);
    navigate("/checkout?modo=imediato");
  };

  const currentScreen = useMemo(() => {
    if (path === "/conta") return html`<${AccountPage} auth=${auth} />`;
    if (path === "/ofertas") return html`<${OffersPage} auth=${auth} notify=${notify} onUseCoupon=${code => { setCartCoupon(code); navigate("/sacola"); }} />`;
    if (path === "/ajuda") return html`<${HelpPage} auth=${auth} />`;
    if (path === "/conta/correio") return html`<${MailPage} auth=${auth} route=${route} box=${notificationBox}
      refresh=${refreshNotifications} readAll=${readNotifications} />`;
    if (path === "/conta/privacidade") return html`<${PrivacyPage} auth=${auth} />`;
    if (path === "/conta/favoritos") return html`<${FavoritesPage} auth=${auth} />`;
    if (path === "/confirmar-email") return html`<${ConfirmEmailPage} auth=${auth} onConfirmed=${refreshAuth} />`;
    if (path === "/conta/endereco") {
      if (auth.ready && !auth.authenticated) return html`<main className="lc-page">
        <${AppLink} href=${buildLoginUrl(path)} className="lc-btn lc-btn-primary">Entrar para salvar endereço<//>
      </main>`;
      if (!auth.ready) return null;
      return html`<${AddressPage} addresses=${addresses} onChange=${setAddresses} notify=${notify}
        backHref=${parseRoute(route).params.get("voltar") === "sacola" ? "/sacola" : "/conta"} />`;
    }
    if (path === "/conta/digitais") return html`<${DigitalProductsPage} auth=${auth} />`;
    if (path === "/conta/vip") return html`<${VipPage} auth=${auth} />`;
    const rewardDelivery = path.match(/^\/conta\/bau\/(\d+)\/entrega$/);
    if (rewardDelivery) return html`<${RewardDeliveryPage} id=${rewardDelivery[1]} auth=${auth} />`;
    if (path === "/conta/beneficios")
      return html`<${BenefitsPage} auth=${auth} onAuthRefresh=${refreshAuth} notify=${notify} />`;
    if (path === "/passe") {
      const products = [...(homeData?.destaques || []), ...(homeData?.novidades || [])];
      const uniqueProducts = [...new Map(products.map(product => [product.id, product])).values()];
      return html`<${PassPage} auth=${auth} route=${route} notify=${notify} notifyGain=${notifyGain} products=${uniqueProducts} />`;
    }
    if (path === "/passe/missoes") return html`<${PassMissionsPage} auth=${auth} demoProducts=${homeData?.destaques || []} />`;
    if (path === "/sacola") {
      return html`
        <${CartPage}
          items=${cart.items}
          saved=${cart.saved}
          saveForLater=${cart.saveForLater}
          moveToCart=${cart.moveToCart}
          updateQuantity=${cart.updateQuantity}
          auth=${auth}
          address=${auth.authenticated ? address : null}
          coupon=${cartCoupon}
          setCoupon=${setCartCoupon}
          removeItem=${id => {
            const item = [...cart.items, ...cart.saved].find(entry => entry.id === id);
            if (!item) return;
            notify("Produto removido do carrinho", item.nome, false, "cart", null, cart.removeItem(id));
          }}
        />
      `;
    }
    if (path === "/checkout") {
      return html`<${CheckoutPage}
        items=${immediateCheckout ? immediateItem ? [immediateItem] : [] : cart.items}
        auth=${auth}
        onAuthRefresh=${refreshAuth}
        address=${auth.authenticated ? address : null}
        addresses=${auth.authenticated ? addresses : []}
        initialCoupon=${immediateCheckout ? "" : cartCoupon}
        immediate=${immediateCheckout}
        clearCart=${immediateCheckout ? clearImmediateCheckout : () => { cart.clearCart(); setCartCoupon(""); }}
      />`;
    }
    if (path === "/perfil") {
      return html`<${ProfilePage} auth=${auth} route=${route} onAuthRefresh=${refreshAuth} notify=${notify} />`;
    }
    if (path === "/pedidos") {
      return html`<${OrdersPage} auth=${auth} addToCart=${addToCartWithTracking} notify=${notify} />`;
    }
    if (path.startsWith("/pedidos/")) {
      const orderId = path.split("/")[2];
      return html`<${OrderDetailPage} orderId=${orderId} route=${route} notify=${notify} addToCart=${addToCartWithTracking} />`;
    }
    if (path === "/comparar") return html`<${ComparePage} onAddToCart=${addToCartWithTracking} />`;
    if (path === "/pagamento/retorno") {
      return html`<${PaymentResultPage} route=${route} />`;
    }
    if (path.startsWith("/catalogo") || path.startsWith("/produtos")) {
      return html`
        <${CatalogPage}
          route=${route}
        />
      `;
    }
    if (path.startsWith("/produto/")) {
      const productId = path.split("/")[2];
      return html`
        <${ProductDetailPage}
          key=${productId}
          productId=${productId}
          reviewRequested=${parseRoute(route).params.get("avaliar") === "1"}
          onAddToCart=${addToCartWithTracking}
          onBuyNow=${buyNow}
          auth=${auth}
          notify=${notify}
          address=${auth.authenticated ? address : null}
        />
      `;
    }
    if (!homeData)
      return html`<main className="lc-page">
        <p role="status">Carregando a loja…</p>
      </main>`;
    return html`
      <${HomePage}
        data=${homeData}
        auth=${auth}
        address=${auth.authenticated ? address : null}
        trail=${html`<${HomeTrail} auth=${auth} notifyGain=${notifyGain} />`}
      />
    `;
  }, [path, route, homeData, auth, cart, cartCoupon, immediateItem, addresses, path === "/conta/correio" && notificationBox]);

  const searchAndNavigate = (searchTerm) => {
    const params = new URLSearchParams();
    if (searchTerm) params.set("busca", searchTerm);
    navigate(`/catalogo${params.toString() ? `?${params.toString()}` : ""}`);
  };

  if (authPageType) return html`<${AuthPage} key=${authPageType} type=${authPageType}
    auth=${auth} route=${route} postJson=${postJson} csrf=${getCsrfToken()} />`;

  return html`
    <div className="lc-app-shell" data-fundo=${LIGHT_PAGES.test(path) ? "claro" : "escuro"}>
      <${NavBar}
        totalItems=${cart.totalItems}
        onSearch=${searchAndNavigate}
        categories=${homeData?.categorias || []}
        route=${route}
        address=${auth.authenticated ? address : null}
        notificationProps=${{
          box: notificationBox, refresh: refreshNotifications, readAll: readNotifications,
        }}
        auth=${auth}
      />
      <${React.Suspense} fallback=${CarregandoPagina}>
        ${auth.authenticated && /^\/(conta|perfil|pedidos)(\/|$)/.test(path) ? html`<${AccountLayout} route=${route}>${currentScreen}<//>` : currentScreen}
      <//>
      <${Footer} auth=${auth} />
      <${CompareBar} path=${path} />
      <div className="lc-gain-region" role="status" aria-label="Ganhos de XP e prêmios">
        ${gains.length ? html`<${GainToast} key=${gains[0].id} item=${gains[0]} dismiss=${dismissGain} />` : null}
      </div>
      <div className="lc-toast-region" role="status">
        ${notice ? html`<${NoticeToast} key=${notice.key} notice=${notice} close=${() => setNotice(null)} />` : null}
      </div>
    </div>
  `;
}

// Clear personal data left in the browser by earlier versions.
localStorage.removeItem("level-commerce-checkout");
localStorage.removeItem("level-commerce-checkout-request");

createRoot(document.getElementById("root")).render(html`<${App} />`);
