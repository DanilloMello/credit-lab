package catalogue

import "testing"

func TestID(t *testing.T) {
	tests := []struct {
		id     ID
		nivel  Nivel
		pai    ID
		temPai bool
	}{
		{"F1", Fundo, "", false},
		{"F1-P1", Programa, "F1", true},
		{"F1-P1-PR2", Produto, "F1-P1", true},
		{"F2-P2-PR2-M2", Modalidade, "F2-P2-PR2", true},
	}

	for _, tt := range tests {
		t.Run(string(tt.id), func(t *testing.T) {
			if got := tt.id.Nivel(); got != tt.nivel {
				t.Errorf("Nivel() = %s, esperado %s", got, tt.nivel)
			}
			pai, temPai := tt.id.Pai()
			if pai != tt.pai || temPai != tt.temPai {
				t.Errorf("Pai() = (%q, %v), esperado (%q, %v)", pai, temPai, tt.pai, tt.temPai)
			}
		})
	}
}
