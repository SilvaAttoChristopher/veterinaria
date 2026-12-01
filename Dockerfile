FROM eclipse-temurin:17-jdk

WORKDIR /app

# Copiar archivos del proyecto
COPY . .

# Dar permisos de ejecución al Maven Wrapper
RUN chmod +x mvnw

# Compilar el proyecto
RUN ./mvnw -B clean package -Dmaven.test.skip=true

# Exponer el puerto
EXPOSE 8080

# Ejecutar la aplicación
CMD ["sh", "-c", "java -jar target/*.jar"]
