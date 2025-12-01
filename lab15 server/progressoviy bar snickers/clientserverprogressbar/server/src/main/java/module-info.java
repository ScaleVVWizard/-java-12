module server {
    requires com.fasterxml.jackson.databind;

    exports com.example;
    opens com.example to com.fasterxml.jackson.databind;
}