package catalogue

import (
	"fmt"
	"strings"
)

type Level int

const (
	Fund Level = iota + 1
	Program
	Product
	Modality
)

func (l Level) String() string {
	switch l {
	case Fund:
		return "fund"
	case Program:
		return "program"
	case Product:
		return "product"
	case Modality:
		return "modality"
	}
	return fmt.Sprintf("Level(%d)", l)
}

// ID is the full path of a node, with the codes separated by a hyphen:
// F1, F1-P1, F1-P1-PR1, F1-P1-PR1-M1. Because the path includes the parent,
// the same code under different parents gives different IDs.
type ID string

const separator = "-"

// Level counts the segments of the path.
func (id ID) Level() Level {
	return Level(strings.Count(string(id), separator) + 1)
}

// Parent returns the path without the last segment. A fund has no parent.
func (id ID) Parent() (ID, bool) {
	i := strings.LastIndex(string(id), separator)
	if i < 0 {
		return "", false
	}
	return id[:i], true
}

// Child builds the ID of a child from its local code.
func (id ID) Child(code string) ID {
	return id + separator + ID(code)
}

// Code is the last segment: the local code of the node among its siblings.
func (id ID) Code() string {
	return string(id[strings.LastIndex(string(id), separator)+1:])
}

func validateCode(code string) error {
	if code == "" || strings.Contains(code, separator) {
		return fmt.Errorf("%w: %q", ErrInvalidCode, code)
	}
	return nil
}
