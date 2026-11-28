package mx.edu.backendacademico.service;

import mx.edu.backendacademico.exception.OperacionAcademicaException;
import mx.edu.backendacademico.repository.jpa.MateriaEntity;
import mx.edu.backendacademico.repository.jpa.MateriaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class InscripcionConcurrenciaTest {

    @Autowired
    private InscripcionService inscripcionService;

    @Autowired
    private AlumnoService alumnoService;

    @Autowired
    private MateriaRepository materiaRepository;

    @Test
    void dosAlumnosSimultaneosEnMateriaConUnLugar() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        var alumno1 = alumnoService.crear("MAT1" + sufijo, "Alumno Uno", "uno." + sufijo + "@ejemplo.edu.mx");
        var alumno2 = alumnoService.crear("MAT2" + sufijo, "Alumno Dos", "dos." + sufijo + "@ejemplo.edu.mx");

        var materia = materiaRepository.saveAndFlush(
                new MateriaEntity("CUP1" + sufijo, "Materia Cupo Uno", 4, 1)
        );

        Long alumno1Id = alumno1.id();
        Long alumno2Id = alumno2.id();
        Long materiaCupoUnoId = materia.getId();

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparo = new CountDownLatch(1);

        Callable<String> tareaAlumno1 = () -> {
            listos.countDown();
            disparo.await();
            try {
                inscripcionService.inscribir(alumno1Id, materiaCupoUnoId);
                return "EXITO";
            } catch (OperacionAcademicaException ex) {
                return "RECHAZADA:" + ex.getMessage();
            }
        };

        Callable<String> tareaAlumno2 = () -> {
            listos.countDown();
            disparo.await();
            try {
                inscripcionService.inscribir(alumno2Id, materiaCupoUnoId);
                return "EXITO";
            } catch (OperacionAcademicaException ex) {
                return "RECHAZADA:" + ex.getMessage();
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> f1 = pool.submit(tareaAlumno1);
            Future<String> f2 = pool.submit(tareaAlumno2);

            assertTrue(listos.await(5, TimeUnit.SECONDS), "Ambos hilos deberían estar listos");
            disparo.countDown();

            String r1 = f1.get();
            String r2 = f2.get();

            long exitos = List.of(r1, r2).stream().filter("EXITO"::equals).count();
            long rechazadas = List.of(r1, r2).stream().filter(s -> s.startsWith("RECHAZADA")).count();

            assertEquals(1, exitos);
            assertEquals(1, rechazadas);
        } finally {
            pool.shutdownNow();
        }
    }
}