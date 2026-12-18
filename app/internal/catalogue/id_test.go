package catalogue

import "testing"

func TestID(t *testing.T) {
	tests := []struct {
		id        ID
		level     Level
		parent    ID
		hasParent bool
		code      string
	}{
		{"F1", Fund, "", false, "F1"},
		{"F1-P1", Program, "F1", true, "P1"},
		{"F1-P1-PR2", Product, "F1-P1", true, "PR2"},
		{"F2-P2-PR2-M2", Modality, "F2-P2-PR2", true, "M2"},
	}

	for _, tt := range tests {
		t.Run(string(tt.id), func(t *testing.T) {
			if got := tt.id.Level(); got != tt.level {
				t.Errorf("Level() = %s, want %s", got, tt.level)
			}
			parent, hasParent := tt.id.Parent()
			if parent != tt.parent || hasParent != tt.hasParent {
				t.Errorf("Parent() = (%q, %v), want (%q, %v)", parent, hasParent, tt.parent, tt.hasParent)
			}
			if got := tt.id.Code(); got != tt.code {
				t.Errorf("Code() = %q, want %q", got, tt.code)
			}
		})
	}
}
