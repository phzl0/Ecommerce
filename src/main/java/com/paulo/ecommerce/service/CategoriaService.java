package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.Categoria;
import com.paulo.ecommerce.repository.CategoriaRepository;
import org.springframework.cache.annotation.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;

    public CategoriaService(CategoriaRepository categoriaRepository) {
        this.categoriaRepository = categoriaRepository;
    }

    @Cacheable("categorias")
    public List<Categoria> listarTodas() {
        return categoriaRepository.findAll();
    }

    public List<CategoriaRepository.Resumo> listarResumo() {
        return categoriaRepository.listarResumo();
    }

    public Categoria buscarPorId(Long id) {
        return categoriaRepository.findById(id)
                .orElseThrow(() ->
                        new RecursoNaoEncontradoException("Categoria", id));
    }

    @Transactional
    @CacheEvict(value = "categorias", allEntries = true)
    public Categoria salvar(Categoria categoria) {
        return categoriaRepository.save(categoria);
    }

    /** Comissão do marketplace nesta categoria, de 0% a 50%. Vale para as vendas aprovadas daqui em diante. */
    @Transactional
    @CacheEvict(value = "categorias", allEntries = true)
    public void definirComissao(Long id, java.math.BigDecimal percentual) {
        if (percentual == null || percentual.signum() < 0 || percentual.compareTo(new java.math.BigDecimal("50")) > 0)
            throw new IllegalArgumentException("A comissão vai de 0% a 50%.");
        buscarPorId(id).setComissaoPercentual(percentual.setScale(2, java.math.RoundingMode.HALF_UP));
    }

    @Transactional
    @CacheEvict(value = {"categorias", "produtos"}, allEntries = true)
    public void deletar(Long id) {
        categoriaRepository.deleteById(id);
    }
}