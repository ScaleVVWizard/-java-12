module client {
    requires javafx.controls;
    requires javafx.graphics;
    requires javafx.base;
    requires com.fasterxml.jackson.databind;

    exports com.example;
    opens com.example to com.fasterxml.jackson.databind, javafx.graphics;
}