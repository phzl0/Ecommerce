/**
 * Página /passe/premium: Gratuito × Premium, como nos jogos. Os números vêm da trilha e das missões da
 * temporada (nada inventado): prêmios de cada trilha, lendários, XP das missões Premium e o preço.
 */
import { useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, currency, html, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { ARTE } from "./jogo.js";
import { BannerPasseArte, BauDourado, BauMadeiraAberta } from "./passe-arte.js";
import { comprarPremium, usePassOverview } from "./passe-dados.js";

const arteDe = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;

export function PassPremiumPage({ auth }) {
  const overview = usePassOverview(auth);
  const { pass, levels } = overview;
  const [comprando, setComprando] = useState(false);
  const [erro, setErro] = useState("");
  const lista = levels || [];
  const gratis = lista.filter(r => !r.premium);
  const premium = lista.filter(r => r.premium);
  const lendarios = tipo => tipo.filter(r => r.destaque === "lendario");
  const missoes = pass ? [...pass.missoesDiarias, ...pass.missoesSemanais, ...pass.missoesMensais] : [];
  const missoesPremium = missoes.filter(m => m.premium);
  const xpPremium = missoesPremium.reduce((soma, m) => soma + m.xpRecompensa, 0);
  const vitrine = lendarios(premium).sort((a, b) => a.nivel - b.nivel).slice(0, 3);
  const ativo = Boolean(pass?.premiumAtivo);

  async function comprar() {
    if (!auth.authenticated) { window.location.assign(buildLoginUrl("/passe/premium")); return; }
    setComprando(true); setErro("");
    try { await comprarPremium(); } catch (falha) { setErro(falha.message || "Não foi possível iniciar a compra."); setComprando(false); }
  }

  const botao = ativo ? html`<span className="lc-pp-ativo"><${Icon} name="shield" /> Premium ativo nesta temporada</span>`
    : auth.ready && auth.authenticated && !auth.compraPremium ? html`<span className="lc-pp-ativo">O Premium abre em breve.</span>`
    : html`<button type="button" className="lc-btn lc-btn-primary lc-pp-comprar" disabled=${comprando} onClick=${comprar}>
      ${comprando ? "Abrindo…" : auth.authenticated ? `Liberar Premium${pass?.precoPremium ? ` · ${currency(pass.precoPremium)}` : ""}` : "Entrar e liberar Premium"}</button>`;

  const linhas = [
    ["Prêmios da trilha", `${gratis.length} prêmios`, `+${premium.length} prêmios`],
    ["Prêmios lendários", `${lendarios(gratis).length}`, `+${lendarios(premium).length}`],
    ["Missões diárias, semanais e do mês", true, true],
    ["Missões Premium", false, missoesPremium.length ? `${missoesPremium.length} missões · ${pontos(xpPremium)} XP` : "Exclusivas"],
    ["Lendário físico garantido ao comprar", false, true],
    ["Escolha do prêmio no último nível", true, true],
    ["XP de compras (5.000 XP por R$ 1)", true, true],
  ];
  const celula = v => v === true ? html`<span className="lc-pp-sim" aria-label="Sim">✓</span>`
    : v === false ? html`<span className="lc-pp-nao" aria-label="Não">✗</span>` : v;

  return html`<main className="lc-pp-main">
    <header className="lc-rewards-banner lc-level-pass-header lc-pp-banner">
      <div className="lc-page lc-rewards-banner-content com-arte">
        <div>
          <span className="lc-eyebrow">PASSLEVEL</span>
          <h1>Gratuito ou Premium?</h1>
          <p>Compare as duas trilhas e escolha como jogar a temporada.</p>
        </div>
        <${BannerPasseArte} />
      </div>
      <span className="lc-banner-degrade" aria-hidden="true"></span>
    </header>
    <section className="lc-page lc-pp" aria-label="Comparação das trilhas">
      ${erro || overview.error ? html`<p className="lc-form-notice error" role="alert">${erro || overview.error}</p>` : null}
      <div className="lc-pp-cartas">
        <article className="lc-pp-carta gratis">
          <span className="lc-pp-selo">Grátis</span>
          <${BauMadeiraAberta} minis=${lendarios(gratis).slice(0, 3).map(arteDe)} />
          <h2>Trilha gratuita</h2>
          <p className="lc-pp-preco">R$ 0</p>
          <ul>
            <li><${Icon} name="check" /> ${gratis.length || "Vários"} prêmios na temporada</li>
            <li><${Icon} name="check" /> Missões todo dia</li>
            <li><${Icon} name="check" /> Prêmio lendário no último nível</li>
          </ul>
          <small>Já está ativa na sua conta.</small>
        </article>
        <article className=${`lc-pp-carta premium${ativo ? " ativo" : ""}`}>
          <span className="lc-pp-brilho" aria-hidden="true"></span>
          <span className="lc-pp-particulas" aria-hidden="true">${[0, 1, 2, 3, 4, 5].map(i => html`<i key=${i} style=${{ "--i": i }}></i>`)}</span>
          <span className="lc-pp-selo">Premium</span>
          <${BauDourado} minis=${vitrine.map(arteDe)} />
          <h2>Trilha Premium</h2>
          <p className="lc-pp-preco">${pass?.precoPremium ? currency(pass.precoPremium) : "Por temporada"}</p>
          <ul>
            <li><${Icon} name="check" /> Tudo do gratuito e mais ${premium.length || "vários"} prêmios</li>
            <li><${Icon} name="check" /> ${lendarios(premium).length || "Vários"} prêmios lendários</li>
            <li><${Icon} name="check" /> ${missoesPremium.length ? `${missoesPremium.length} missões extras com ${pontos(xpPremium)} XP` : "Missões extras exclusivas"}</li>
            <li><${Icon} name="check" /> Lendário físico garantido ao comprar</li>
          </ul>
          ${botao}
        </article>
      </div>

      ${vitrine.length ? html`<section className="lc-pp-vitrine" aria-label="Lendários do Premium">
        <h2>Lendários do Premium</h2>
        <ul>${vitrine.map(r => html`<li key=${r.recompensaId}>
          <span className="lc-pp-vitrine-foto"><img src=${arteDe(r)} alt="" loading="lazy" decoding="async" /></span>
          <small>Nível ${r.nivel}</small><strong>${r.titulo}</strong></li>`)}</ul>
      </section>` : null}

      <section className="lc-pp-tabela" aria-label="Diferenças entre as trilhas">
        <h2>O que muda</h2>
        <table>
          <thead><tr><th scope="col">Benefício</th><th scope="col">Gratuito</th><th scope="col" className="premium">Premium</th></tr></thead>
          <tbody>${linhas.map(([nome, g, p]) => html`<tr key=${nome}><th scope="row">${nome}</th><td>${celula(g)}</td><td className="premium">${celula(p)}</td></tr>`)}</tbody>
        </table>
        <p className="lc-pp-nota"><small>O Premium vale para a temporada do mês. O XP é o mesmo nas duas trilhas: o Premium libera os prêmios e as missões extras.</small></p>
      </section>

      <div className="lc-pp-final">${botao}<${AppLink} href="/passe#trilha-do-passe" className="lc-btn lc-btn-ghost">Ver a trilha<//></div>
    </section>
  </main>`;
}
