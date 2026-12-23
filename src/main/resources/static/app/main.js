import React, {
  useEffect,
  useMemo,
  useRef,
  useState,
  createRoot,
} from "./vendor/react-bundle.js";

import {
  AppLink, buildLoginUrl, getCsrfToken, getJson, html, navigate, parseRoute, postJson, readStorage, trackPassAction, usePageTitle,
} from "./common.js";
import { Footer, NavBar } from "./layout.js";
import { HomePage } from "./home.js";
import { FavoritesPage, loadFavorites } from "./favoritos.js";
import { cartItem, useCart } from "./sacola.js";
import { AuthPage } from "./experience.js";
import { MailPage } from "./correio.js";
import { CompareBar, ComparePage } from "./comparar.js";
import { GainToast, NoticeToast } from "./pop-ups.js";
import { FaixaEvento } from "./jogo.js";

/**
 * Páginas carregadas só quando abertas: a primeira tela baixa e executa menos JavaScript, o que pesa
 * muito em celular fraco. O servidor pré-carrega só os módulos importados acima (LojaAssets).
 */
const sobDemanda = (carregar, nome) => React.lazy(() => carregar().then(modulo => {
  sessionStorage.removeItem("level-recarregou"); // só um módulo que carregou libera a próxima recarga
  return { default: modulo[nome] };
}, erro => {
  // A loja foi atualizada com a página aberta: a versão antiga dos arquivos saiu do ar. Recarrega uma vez;
  // se falhar de novo, mostra o erro em vez de recarregar sem parar.
  if (!sessionStorage.getItem("level-recarregou")) {
    sessionStorage.setItem("level-recarregou", "1");
    window.location.reload();
    return new Promise(() => {});
  }
  throw erro;
}));
const CatalogPage = sobDemanda(() => import("./catalog.js"), "CatalogPage");
const ProductDetailPage = sobDemanda(() => import("./product.js"), "ProductDetailPage");
const OffersPage = sobDemanda(() => import("./ofertas.js"), "OffersPage");
const HelpPage = sobDemanda(() => import("./ajuda.js"), "HelpPage");
const PrivacyPage = sobDemanda(() => import("./privacidade.js"), "PrivacyPage");
const OpinioesPage = sobDemanda(() => import("./conta-opinioes.js"), "OpinioesPage");
const PerguntasPage = sobDemanda(() => import("./conta-opinioes.js"), "PerguntasPage");
const ComunicacoesPage = sobDemanda(() => import("./conta-opinioes.js"), "ComunicacoesPage");
const ReclamacoesPage = sobDemanda(() => import("./conta-opinioes.js"), "ReclamacoesPage");
const CuponsPage = sobDemanda(() => import("./conta-cupons.js"), "CuponsPage");
const HistoricoPage = sobDemanda(() => import("./conta-cupons.js"), "HistoricoPage");
const VenderPage = sobDemanda(() => import("./conta-vender.js"), "VenderPage");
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
const ConfirmEmailChangePage = sobDemanda(() => import("./conta.js"), "ConfirmEmailChangePage");
const ProfilePage = sobDemanda(() => import("./perfil.js"), "ProfilePage");
const PassPage = sobDemanda(() => import("./passe.js"), "PassPage");
const PassMissionsPage = sobDemanda(() => import("./missoes.js"), "PassMissionsPage");
const PassHistoryPage = sobDemanda(() => import("./passe-historico.js"), "PassHistoryPage");
const EventsPage = sobDemanda(() => import("./eventos-pagina.js"), "EventsPage");
const PasseInicio = sobDemanda(() => import("./passe-inicio.js"), "PasseInicio");
const RewardDeliveryPage = sobDemanda(() => import("./bau.js"), "RewardDeliveryPage");
const VipPage = sobDemanda(() => import("./vip.js"), "VipPage");
const DigitalProductsPage = sobDemanda(() => import("./colecao.js"), "DigitalProductsPage");
const BenefitsPage = sobDemanda(() => import("./bau.js"), "BenefitsPage");
const PublicProfilePage = sobDemanda(() => import("./jogador.js"), "PublicProfilePage");
const SellerStorePage = sobDemanda(() => import("./loja-vendedor.js"), "SellerStorePage");
// Tour guiado do passe (etapa 7): só baixa enquanto houver um tour salvo nesta aba (mesmo nome de CHAVE_TOUR em tutorial.js).
const TourGuiado = sobDemanda(() => import("./tutorial.js"), "TourGuiado");
const lerTour = () => readStorage("level-commerce-tour", null, sessionStorage);
const CarregandoPagina = html`<main className="lc-page lc-page-loading" aria-busy="true"></main>`;

const BUY_NOW_KEY = "level-commerce-buy-now";
const PAGE_TITLES = {
  "/": "", "/ofertas": "Ofertas", "/sacola": "Meu carrinho", "/checkout": "Finalizar compra", "/ajuda": "Central de ajuda", "/conta/correio": "Correio", "/comparar": "Comparar produtos",
  "/pedidos": "Minhas compras", "/pagamento/retorno": "Pagamento", "/perfil": "Meus dados", "/conta": "Minha conta",
  "/conta/favoritos": "Favoritos", "/conta/endereco": "Endereços", "/conta/digitais": "Produtos digitais", "/conta/vip": "Meu VIP",
  "/conta/beneficios": "Meu Baú", "/conta/privacidade": "Privacidade", "/conta/opinioes": "Opiniões", "/conta/perguntas": "Perguntas", "/conta/comunicacoes": "Comunicações", "/conta/cupons": "Cupons", "/conta/reclamacoes": "Reclamações", "/conta/historico": "Histórico", "/conta/vender": "Vender na LEVEL", "/confirmar-email": "Confirmar e-mail", "/confirmar-troca-email": "Trocar e-mail",
  "/passe": "PassLevel", "/passe/missoes": "Missões", "/passe/historico": "Histórico de XP", "/eventos": "Eventos", "/login": "Entrar", "/cadastro": "Criar conta",
  "/recuperar-senha": "Recuperar senha", "/redefinir-senha": "Nova senha",
};
/** null = a própria página define (produto e catálogo). */
const pageTitle = path => PAGE_TITLES[path] ?? (path.startsWith("/pedidos/") ? "Detalhes da compra"
  : /^\/(produto|catalogo)/.test(path) ? null : path.startsWith("/conta/bau/") ? "Entrega da recompensa"
  : path.startsWith("/jogador/") ? "Perfil de jogador" : path.startsWith("/loja/") ? "Loja" : "");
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

const LIGHT_PAGES = /^\/($|catalogo|produtos?(\/|$)|ofertas|comparar|sacola|checkout|pagamento|pedidos|conta(\/|$)|perfil|loja\/)/;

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
  // Ganhos de XP já mostrados na hora (ex.: bônus do tutorial): a notificação do servidor que chega
  // depois com o mesmo XP não abre um segundo aviso (nem uma segunda tela de "subiu de nível").
  const gainsDiretos = useRef([]);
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

  const [tour, setTour] = useState(lerTour);
  useEffect(() => {
    const ouvir = () => setTour(lerTour());
    window.addEventListener("lc-tour", ouvir);
    return () => window.removeEventListener("lc-tour", ouvir);
  }, []);

  const notifyGain = (title, text, kind) => {
    const item = { id: `gain-${++gainSerial.current}`, title, text, kind };
    const xp = kind === "xp" && String(text).match(/^\+([\d.]+) XP/);
    if (xp) gainsDiretos.current.push({ xp: xp[1].replace(/\./g, ""), em: Date.now() });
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
      .filter(item => {
        const xp = String(item.mensagem).match(/^\+([\d.]+) XP/)?.[1]?.replace(/\./g, "");
        gainsDiretos.current = gainsDiretos.current.filter(g => Date.now() - g.em < 20000);
        const repetido = gainsDiretos.current.findIndex(g => g.xp === xp);
        if (repetido < 0) return true;
        gainsDiretos.current.splice(repetido, 1);
        return false;
      })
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
    if (path === "/conta/opinioes") return html`<${OpinioesPage} notify=${notify} />`;
    if (path === "/conta/perguntas") return html`<${PerguntasPage} notify=${notify} />`;
    if (path === "/conta/comunicacoes") return html`<${ComunicacoesPage} notify=${notify} />`;
    if (path === "/conta/cupons") return html`<${CuponsPage} notify=${notify} onUseCoupon=${code => { setCartCoupon(code); navigate("/sacola"); }} />`;
    if (path === "/conta/reclamacoes") return html`<${ReclamacoesPage} />`;
    if (path === "/conta/historico") return html`<${HistoricoPage} notify=${notify} />`;
    if (path === "/conta/vender") return html`<${VenderPage} notify=${notify} />`;
    if (path === "/conta/favoritos") return html`<${FavoritesPage} auth=${auth} />`;
    if (path === "/confirmar-email") return html`<${ConfirmEmailPage} auth=${auth} onConfirmed=${refreshAuth} />`;
    if (path === "/confirmar-troca-email") return html`<${ConfirmEmailChangePage} onConfirmed=${refreshAuth} />`;
    if (path === "/conta/endereco") {
      if (auth.ready && !auth.authenticated) return html`<main className="lc-page">
        <${AppLink} href=${buildLoginUrl(path)} className="lc-btn lc-btn-primary">Entrar para salvar endereço<//>
      </main>`;
      if (!auth.ready) return null;
      return html`<${AddressPage} addresses=${addresses} onChange=${setAddresses} notify=${notify}
        backHref=${parseRoute(route).params.get("voltar") === "sacola" ? "/sacola" : "/conta"} />`;
    }
    if (path === "/conta/digitais") return html`<${DigitalProductsPage} auth=${auth} />`;
    if (path === "/conta/vip") return html`<${VipPage} auth=${auth} notify=${notify} />`;
    const rewardDelivery = path.match(/^\/conta\/bau\/(\d+)\/entrega$/);
    if (rewardDelivery) return html`<${RewardDeliveryPage} id=${rewardDelivery[1]} auth=${auth} />`;
    if (path === "/conta/beneficios")
      return html`<${BenefitsPage} auth=${auth} onAuthRefresh=${refreshAuth} notify=${notify} />`;
    if (path === "/passe") {
      const products = [...(homeData?.destaques || []), ...(homeData?.novidades || [])];
      const uniqueProducts = [...new Map(products.map(product => [product.id, product])).values()];
      return html`<${PassPage} auth=${auth} route=${route} notify=${notify} notifyGain=${notifyGain} products=${uniqueProducts} />`;
    }
    if (path.startsWith("/jogador/")) return html`<${PublicProfilePage} route=${route} />`;
    if (path.startsWith("/loja/")) return html`<${SellerStorePage} route=${route} auth=${auth} />`;
    if (path === "/passe/historico") return html`<${PassHistoryPage} auth=${auth} />`;
    if (path === "/passe/missoes") return html`<${PassMissionsPage} auth=${auth} demoProducts=${homeData?.destaques || []} />`;
    if (path === "/eventos") return html`<${EventsPage} auth=${auth} notifyGain=${notifyGain} />`;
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
        trail=${html`<${React.Suspense} fallback=${html`<section className="lc-section lc-passe-inicio" aria-hidden="true">
          <div className="lc-pl-painel lc-jogo-painel"><header className="lc-pl-topo"><h2><span>Pass</span>Level</h2></header>
          <div className=${`lc-pl-grade lc-pl-reserva${document.querySelector('meta[name="lc-sessao"]') ? "" : " convite"}`}></div></div></section>`}>
          <${PasseInicio} auth=${auth} notifyGain=${notifyGain} /><//>`}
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
      <${FaixaEvento} path=${path} />
      <${React.Suspense} fallback=${CarregandoPagina}>
        ${auth.authenticated && /^\/(conta|perfil|pedidos)(\/|$)/.test(path) ? html`<${AccountLayout} route=${route}>${currentScreen}<//>` : currentScreen}
      <//>
      <${Footer} auth=${auth} />
      <${CompareBar} path=${path} />
      ${tour && auth.authenticated && tour.conta === auth.id ? html`<${React.Suspense} fallback=${null}>
        <${TourGuiado} tour=${tour} path=${path} notifyGain=${notifyGain} /><//>` : null}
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
