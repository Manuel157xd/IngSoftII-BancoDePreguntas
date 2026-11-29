package com.taller2.presentacion.swing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import javax.swing.JComboBox;
import javax.swing.JCheckBox;
import javax.swing.JTextField;
import java.util.List;

import org.junit.jupiter.api.Test;

class PreguntasViewTest {

    @Test
    void actualizaOpcionesCorrectasMientrasSeEscribenSinGuardar() {
        JTextField options = new JTextField();
        JComboBox<Integer> correctOption = new JComboBox<>();
        PreguntasView.vincularOpcionesCorrectas(options, correctOption);

        options.setText("Opcion A|Opcion B|Opcion C|Opcion D");

        assertEquals(4, correctOption.getItemCount());
        correctOption.setSelectedIndex(2);
        assertEquals(2, correctOption.getSelectedItem());
    }

    @Test
    void noOfreceOpcionVaciaMientrasSeEscribeElSeparador() {
        JTextField options = new JTextField();
        JComboBox<Integer> correctOption = new JComboBox<>();
        PreguntasView.vincularOpcionesCorrectas(options, correctOption);

        options.setText("Opcion A|Opcion B|");

        assertEquals(2, correctOption.getItemCount());
    }

    @Test
    void debeIgnorarSeleccionPorDefectoCuandoElComboEstaVacio() {
        JComboBox<String> difficulty = new JComboBox<>();

        assertDoesNotThrow(() -> PreguntasView.seleccionarPrimeraOpcionSiExiste(difficulty));
    }

    @Test
    void limitaSeleccionDeRevisoresATres() {
        List<JCheckBox> reviewers = List.of(
                new JCheckBox(), new JCheckBox(), new JCheckBox(), new JCheckBox()
        );
        reviewers.get(0).setSelected(true);
        reviewers.get(1).setSelected(true);
        reviewers.get(2).setSelected(true);

        PreguntasView.actualizarDisponibilidadRevisores(reviewers);

        assertEquals(true, reviewers.get(0).isEnabled());
        assertEquals(true, reviewers.get(1).isEnabled());
        assertEquals(true, reviewers.get(2).isEnabled());
        assertEquals(false, reviewers.get(3).isEnabled());

        reviewers.get(1).setSelected(false);
        PreguntasView.actualizarDisponibilidadRevisores(reviewers);

        assertEquals(true, reviewers.get(3).isEnabled());
    }
}
