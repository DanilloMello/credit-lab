package catalogue

import (
	"fmt"
	"strings"
)

type Nivel int

const (
	Fundo Nivel = iota + 1
	Programa
	Produto
	Modalidade
)

func (n Nivel) String() string {
	switch n {
	case Fundo:
		return "fundo"
	case Programa:
		return "programa"
	case Produto:
		return "produto"
	case Modalidade:
		return "modalidade"
	}
	return fmt.Sprintf("Nível(%d)", n)
}

//	ID é o caminho completo de um nó, com os códigos separados por hífen:
//	F1, F1-P1, F1-P1-PR1, F1-P1-PR1-M1. Como o caminho inclui o pai,
//
// o mesmo código em pais diferentes dá ID's diferentes
type ID string

const separador = "-"

// Nivel conta os segmentos do caminho
func (id ID) Nivel() Nivel {
	return Nivel(strings.Count(string(id), separador) + 1)
}

// Pai devolve o caminho sem o último segmento. Um fundo não tem pai.
func (id ID) Pai() (ID, bool) {
	i := strings.LastIndex(string(id), separador)
	if i < 0 {
		return "", false
	}
	return id[:i], true
}

// Filho monta o ID de um filho a partir do código local dele.
func (id ID) Filho(codigo string) ID {
	return id + separador + ID(codigo)
}

func validarCodigo(codigo string) error {
	if codigo == "" || strings.Contains(codigo, separador) {
		return fmt.Errorf("%w: %q", ErrCodigoInvalido, codigo)
	}
	return nil
}
