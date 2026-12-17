package com.paulo.ecommerce.model;
import jakarta.persistence.*;
@Entity
@Table(name="digital_codigos", uniqueConstraints=@UniqueConstraint(columnNames={"produto_id","hash"}))
public class DigitalCodigo {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public Long produtoId;
 @Convert(converter=Cifrados.CodigoDigital.class) @Column(nullable=false,length=1000) public String valor; // cifrado no banco
 /** Índice (HMAC) do código: evita duplicados sem guardar o código aberto. */
 @Column(nullable=false,length=64) public String hash;
 @Column(nullable=false,length=20) public String estado = "DISPONIVEL";
}
