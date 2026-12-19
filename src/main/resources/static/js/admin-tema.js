// Sem defer e no topo da página: aplica a escolha antes de desenhar, para não piscar. Vale neste navegador.
try { if (localStorage.getItem('level-admin-tema') === 'claro') document.documentElement.dataset.adminTema = 'claro'; } catch {}
