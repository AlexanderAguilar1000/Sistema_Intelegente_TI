# Spec 001 — MVP de gestión de incidentes con clasificación y diagnóstico asistidos por IA

## 1. Contexto y objetivo
Los equipos de soporte de TI resuelven incidentes que a menudo se repiten, pero las soluciones quedan dispersas y cada técnico vuelve a diagnosticar desde cero. Además, clasificar y priorizar a mano cada incidente consume tiempo del supervisor y produce criterios inconsistentes.

**Objetivo del MVP:** permitir que un supervisor registre incidentes, que un asistente de IA experto en soporte de TI los clasifique automáticamente, que el supervisor los asigne a un técnico del área responsable, y que ese técnico obtenga una recomendación de diagnóstico paso a paso basada en incidentes similares ya resueltos. Cada solución registrada se propone como conocimiento y pasa a ser reutilizable para futuros incidentes cuando el supervisor la aprueba.

## 2. Usuarios
- **Supervisor**: registra incidentes, revisa y corrige su clasificación, los asigna o reasigna a técnicos del área responsable, da de alta técnicos y decide qué soluciones resueltas se incorporan al histórico. Ve todos los incidentes, en modo consulta. Los supervisores vienen precargados.
- **Técnico**: pertenece a un área técnica y solo puede recibir incidentes de esa área. Ve solo los incidentes que tiene asignados, consulta su detalle, pide una recomendación a la IA, trabaja el incidente y registra la solución. Lo da de alta un supervisor.

El MVP **no autentica a nadie**: no hay contraseñas ni sesiones. El usuario activo se elige de una lista y el sistema actúa en su nombre (RF-1).

## 3. Historias de usuario
- **HU-1** Como usuario, quiero elegir quién soy para que el sistema me muestre solo las funciones de mi rol y atribuya mis acciones a mi nombre.
- **HU-2** Como supervisor, quiero dar de alta técnicos indicando su área técnica para poder asignarles incidentes de esa área.
- **HU-3** Como supervisor, quiero registrar un incidente para que quede documentado y se clasifique automáticamente sin esfuerzo manual.
- **HU-4** Como supervisor, quiero corregir la clasificación propuesta por la IA para que tipo, prioridad y área sean correctos.
- **HU-5** Como supervisor, quiero asignar y reasignar incidentes a técnicos del área responsable para distribuir el trabajo.
- **HU-6** Como supervisor o técnico, quiero listar los incidentes y filtrarlos por prioridad para atender primero lo más urgente.
- **HU-7** Como técnico, quiero ver el detalle de un incidente asignado para entender el problema.
- **HU-8** Como técnico, quiero pulsar "Analizar con IA" para recibir pasos de solución basados en incidentes similares ya resueltos.
- **HU-9** Como técnico, quiero registrar la solución y resolver el incidente para cerrarlo y proponer esa solución como conocimiento.
- **HU-10** Como técnico, quiero cerrar sin solución los incidentes duplicados o no reproducibles para que no ensucien el conocimiento histórico.
- **HU-11** Como supervisor o técnico, quiero ver indicadores de mi trabajo calculados por el sistema para saber cuánto hay abierto, en curso y resuelto.
- **HU-12** Como supervisor, quiero un panel de entrada que me diga qué requiere mi atención ahora (sin asignar, sin iniciar, sin clasificar, soluciones por revisar) y cómo está repartida la carga entre técnicos, para actuar primero sobre lo urgente y asignar con criterio.
- **HU-13** Como supervisor, quiero aprobar o rechazar las soluciones resueltas antes de que entren al histórico, para que solo se reutilice conocimiento revisado.

## 4. Requisitos funcionales

### RF-1 Identificación del usuario activo (sin autenticación)
- El sistema deberá ofrecer la lista de usuarios existentes con su nombre, rol y área, para que se elija cuál está actuando.
- Cuando se seleccione un usuario, el sistema deberá considerarlo el **usuario activo**, mostrarle solo las funciones de su rol y atribuirle todas las acciones que realice (RNF-6).
- Mientras no haya usuario activo, el sistema deberá impedir cualquier acción sobre incidentes.
- Si el usuario activo intenta una función que no corresponde a su rol, entonces el sistema deberá denegarla.
- Cuando se cambie de usuario activo, el sistema deberá aplicar de inmediato el rol y el área del nuevo usuario.
- El MVP **no verifica la identidad**: no hay contraseñas, sesiones ni control de acceso real, por lo que esta versión no es apta para producción.

### RF-2 Alta de técnicos
- Cuando el supervisor registre un técnico con nombre, usuario y **área técnica**, el sistema deberá crearlo con rol técnico y esa área.
- El sistema deberá aceptar como área únicamente un valor del catálogo de áreas de RF-5.
- Si el nombre de usuario ya existe, entonces el sistema deberá rechazar el alta e indicarlo.
- Si falta algún dato obligatorio, entonces el sistema deberá rechazar el alta indicando el campo faltante.
- Cada técnico deberá pertenecer exactamente a un área.
- Si el nombre completo contiene números o símbolos distintos de espacios, apóstrofes o guiones, entonces el sistema deberá rechazar el alta indicando el motivo.

### RF-3 Registro de incidente y clasificación (flujo síncrono)
- Cuando el supervisor registre un incidente con título y descripción, el sistema deberá solicitar su clasificación (RF-4) y esperar la respuesta hasta el límite de RNF-1 antes de confirmar el registro.
- Cuando la clasificación llegue a tiempo y sea válida, el sistema deberá guardar el incidente en estado **Registrado** ya clasificado, con fecha de creación y el supervisor que lo creó, y mostrárselo clasificado.
- Si se supera el límite de espera o la clasificación no es válida, entonces el sistema deberá guardar igualmente el incidente en estado **Registrado**, marcarlo como **pendiente de clasificación** e informar al supervisor en la misma pantalla.
- Si el incidente queda pendiente porque la IA indicó que el texto no tiene información suficiente, entonces el sistema deberá decírselo al supervisor en esa misma pantalla, para que pueda completar la descripción o clasificarlo a mano; en cualquier otro fallo mostrará el aviso genérico de pendiente. *(enmienda)*
- Si falta el título o la descripción, entonces el sistema deberá rechazar el registro indicando el campo faltante, sin consultar a la IA.
- El sistema no deberá perder nunca un incidente por un fallo de la IA.

### RF-4 Clasificación automática con IA
- Cuando se solicite la clasificación de un incidente, el sistema deberá pedir al asistente de IA, en el papel de experto en soporte de TI, que determine su **tipo**, **prioridad** y **área** a partir del título y la descripción.
- El sistema deberá aceptar únicamente respuestas cuyos tres valores pertenezcan a los catálogos de RF-5; si alguno no pertenece, deberá descartar la respuesta completa.
- Cuando la clasificación sea válida, el sistema deberá guardarla junto al incidente y marcarla como "clasificado por IA".
- Cuando el supervisor pida reintentar la clasificación de un incidente pendiente, el sistema deberá volver a solicitarla con las mismas reglas.
- Si el título y la descripción no contienen información suficiente para determinar tipo, prioridad y área (por ejemplo, texto sin sentido como "qqqq"), entonces el asistente de IA deberá indicarlo en lugar de elegir valores del catálogo, y el sistema no deberá clasificar el incidente: lo dejará pendiente de clasificación. *(enmienda)*
- Cuando el supervisor reintente la clasificación de un incidente pendiente y este siga pendiente, el sistema deberá decirle el motivo en esa misma pantalla: que la descripción no tiene información suficiente para clasificarlo, o, en cualquier otro fallo, un aviso genérico de que la IA no pudo clasificarlo. Si el reintento clasifica el incidente, no se muestra ningún aviso de pendiente. *(enmienda)*
- La marca de pendiente de clasificación deberá ser independiente del estado del incidente.

### RF-5 Catálogos cerrados
- El sistema deberá usar como **prioridades** exclusivamente: Alta, Media, Baja.
- El sistema deberá usar como **tipos** exclusivamente: Bug, Rendimiento, Acceso, Hardware, Red, Configuración.
- El sistema deberá usar como **áreas técnicas** exclusivamente: Infraestructura, Aplicaciones, Base de datos, Seguridad, Soporte a usuario.
- El área representa al equipo técnico responsable de atender el incidente, y es la que determina qué técnicos pueden recibirlo (RF-7).

### RF-6 Corrección manual de la clasificación
- Mientras un incidente no esté cerrado (Resuelto o Cerrado sin solución), cuando el supervisor modifique su tipo, prioridad o área eligiendo valores del catálogo, el sistema deberá guardar el cambio y marcar la clasificación como "corregida manualmente".
- Cuando el supervisor clasifique a mano un incidente pendiente de clasificación, el sistema deberá quitarle esa marca.
- Si el cambio de área deja al técnico asignado fuera del área responsable, entonces el sistema deberá retirarle la asignación y devolver el incidente a estado **Registrado**, informando al supervisor.
- Si el incidente está cerrado, entonces el sistema deberá impedir cambiar su clasificación.

### RF-7 Asignación y reasignación
- Si un incidente está pendiente de clasificación, entonces el sistema deberá impedir asignarlo hasta que tenga área (por reintento de IA o clasificación manual).
- Cuando el supervisor asigne un incidente clasificado a un técnico del área responsable, el sistema deberá pasarlo a **Asignado** y registrar técnico, fecha y supervisor.
- Si el técnico elegido no pertenece al área del incidente, entonces el sistema deberá rechazar la asignación indicando el motivo.
- Cuando el supervisor seleccione un incidente para asignar, el sistema deberá ofrecer únicamente técnicos del área responsable.
- Mientras un incidente esté Asignado o En progreso, cuando el supervisor lo reasigne a otro técnico del área, el sistema deberá cambiar el responsable, dejarlo en estado **Asignado** y registrar la reasignación.
- Si el técnico elegido ya es el responsable del incidente, entonces el sistema deberá rechazar la reasignación indicando el motivo, sin cambiar su estado ni sus fechas; la interfaz no deberá permitir confirmarla.
- Si el incidente está cerrado, entonces el sistema deberá impedir asignarlo o reasignarlo.
- Si un técnico que ha dejado de ser el responsable intenta actuar sobre el incidente, entonces el sistema deberá rechazar la acción explicando que ya no está asignado a él.

### RF-8 Listado y filtrado
- Cuando el supervisor abra el listado, el sistema deberá permitirle ver todos los incidentes, repartidos en las vistas de la enmienda de vistas, con título, estado, tipo, prioridad, área, técnico asignado y fecha.
- Cuando el técnico abra el listado, el sistema deberá mostrar solo los incidentes que tiene asignados.
- Cuando el usuario filtre por prioridad (Alta, Media o Baja), el sistema deberá mostrar solo los incidentes de esa prioridad dentro de los que puede ver.
- Donde un incidente esté pendiente de clasificación, el sistema deberá mostrarlo sin tipo, prioridad ni área, y excluirlo de los filtros por prioridad.
- El sistema deberá permitir al supervisor localizar los incidentes pendientes de clasificación, ya que son los únicos que no puede asignar.
- Si no hay incidentes que mostrar, entonces el sistema deberá indicar que la lista está vacía.
- *(Enmienda — paginación)* El sistema deberá devolver el listado **paginado**: 20 incidentes por página por defecto, como máximo 100, ordenados del más reciente al más antiguo por fecha de creación (salvo lo que indica la enmienda de orden del técnico). Con cada página deberá indicar el número de página, su tamaño, el total de incidentes que cumplen los filtros y el total de páginas.
- Si se pide una página fuera de rango, entonces el sistema deberá devolver una página vacía con los totales reales; si el tamaño pedido no es válido (menor que 1 o mayor que 100), deberá rechazar la petición indicando el motivo.
- *(Enmienda — filtros en el servidor)* Todos los filtros deberán aplicarse en el sistema antes de paginar, nunca sobre la página ya recibida: prioridad, estado, pendientes de clasificación, **sin asignar** (Registrado y ya clasificado), **soluciones por revisar** (Resuelto con la solución pendiente de revisión, RF-13), **abiertos** (ni Resueltos ni Cerrados, de modo que el indicador "Alta prioridad" del Panel y el listado que abre cuenten lo mismo) y búsqueda por texto en el título o el código. Los filtros se combinan entre sí y siempre dentro de los incidentes que el usuario puede ver.
- *(Enmienda — vistas del listado)* El listado deberá ofrecer al supervisor y al técnico tres vistas en forma de pestañas:
  - **Activos**: Registrado, Asignado y En progreso.
  - **Finalizados**: Resuelto y Cerrado sin solución.
  - **Todos**: los cinco estados.
- Cuando el usuario abra el listado sin indicar una vista ni un filtro que la determine, el sistema deberá mostrar **Activos**. Ningún incidente deberá ocultarse por antigüedad.
- La vista deberá aplicarse en el sistema antes de paginar, combinada con los demás filtros y con la búsqueda; los totales y las páginas deberán corresponder a la vista elegida.
- Cuando el usuario cambie de vista, el sistema deberá volver a la primera página, conservar la búsqueda y el filtro de prioridad, y quitar el filtro por estado si no pertenece a la nueva vista.
- Donde se ofrezca el filtro por estado, deberá mostrar únicamente los estados de la vista elegida.
- Cuando el usuario limpie los filtros, el sistema deberá volver a **Activos**.
- Cuando se abra el listado con un filtro ya aplicado, el sistema deberá mostrar la vista que contiene sus resultados: **Finalizados** para soluciones por revisar o para un estado Resuelto o Cerrado sin solución, y **Activos** para sin asignar, abiertos, pendientes de clasificación o un estado activo.
- *(Enmienda — orden del técnico)* Mientras el técnico vea la vista **Activos**, el sistema deberá ordenar sus incidentes por prioridad (Alta, Media, Baja) y, a igual prioridad, del más antiguo al más reciente por fecha de creación. El orden deberá aplicarse antes de paginar. En las vistas Finalizados y Todos, y en el listado del supervisor, se mantiene del más reciente al más antiguo.

### RF-9 Detalle del incidente
- Cuando el técnico abra un incidente asignado a él, el sistema deberá mostrar título, descripción, clasificación, estado, fechas, la última recomendación mostrada mientras la pantalla siga abierta si la hubo, y la solución o el motivo de cierre si existen.
- Cuando el supervisor abra cualquier incidente, el sistema deberá mostrar la misma información en modo consulta, sin la opción "Analizar con IA".
- Si un técnico intenta abrir un incidente que no tiene asignado, entonces el sistema deberá denegar el acceso.

### RF-10 Inicio del trabajo
- Cuando el técnico indique que empieza a trabajar un incidente Asignado a él, el sistema deberá pasarlo a **En progreso**.

### RF-11 Analizar con IA (recomendación basada en casos similares)
- Mientras un incidente esté Asignado o En progreso, el sistema deberá ofrecer la opción "Analizar con IA" únicamente al técnico asignado.
- Cuando el técnico pulse "Analizar con IA", el sistema deberá buscar en el histórico (RF-13) los **3 incidentes resueltos más parecidos en significado**, sin limitarse a su área, descartando los que no superen el umbral mínimo de parecido.
- Cuando existan casos por encima del umbral, el sistema deberá enviar a la IA el incidente actual y las soluciones de esos casos, y pedirle una recomendación de diagnóstico paso a paso basada en ellos.
- Cuando la IA devuelva la recomendación, el sistema deberá mostrar los pasos numerados y los incidentes similares usados como referencia.
- Si ningún caso supera el umbral o el histórico está vacío, entonces el sistema deberá pedir una recomendación general y mostrarla indicando claramente que no se basa en casos previos.
- El sistema deberá validar que la respuesta contenga al menos un paso con texto; si no lo cumple, deberá tratarla como fallo.
- Si la IA no responde, falla o devuelve una respuesta inválida, entonces el sistema deberá mostrar un mensaje de error, permitir reintentar y no alterar el incidente.
- Mientras un análisis esté en curso, el sistema deberá indicar que se está procesando e impedir lanzar otro análisis del mismo incidente.
- El sistema deberá presentar la recomendación como sugerencia; la decisión final es del técnico.

### RF-12 Resolución y registro de la solución
- Cuando el técnico registre una solución de al menos 30 caracteres en un incidente En progreso asignado a él, el sistema deberá pasarlo a **Resuelto** y guardar la solución, la fecha de resolución y el técnico.
- Si la solución está vacía o no alcanza la longitud mínima, entonces el sistema deberá rechazar la resolución indicando el motivo.
- Si el incidente no está En progreso, entonces el sistema deberá impedir resolverlo.
- Mientras un incidente esté Resuelto, el sistema deberá impedir modificar su contenido, su clasificación y su asignación, y deberá impedir reabrirlo; solo se permitirá decidir sobre su solución: aprobarla o rechazarla (RF-13).

### RF-13 Histórico y búsqueda de casos similares
- El histórico deberá estar formado por los incidentes del sistema en estado Resuelto cuya solución haya aprobado el supervisor, junto con esa solución; no existirá un almacén de conocimiento separado ni carga inicial de casos.
- Cuando un incidente pase a Resuelto, el sistema deberá dejar su solución **pendiente de revisión** y no indexarla todavía: ninguna solución entra al histórico sin que el supervisor la apruebe. *(enmienda)*
- Cuando el supervisor apruebe la solución de un incidente Resuelto pendiente de revisión, el sistema deberá indexarlo por significado junto con su solución para que pueda recuperarse en futuros análisis (RF-11), y marcarlo como **indexado**.
- Cuando el supervisor rechace la solución de un incidente Resuelto pendiente de revisión, el sistema deberá marcarla como **rechazada**, no incorporarla nunca al histórico y dejar de ofrecerla para revisar.
- Solo el supervisor podrá aprobar o rechazar una solución, y solo mientras esté pendiente de revisión; una solución ya indexada o rechazada no podrá cambiar de decisión en el MVP.
- Si la indexación falla al aprobar, entonces el sistema deberá mantener el incidente como Resuelto y con la solución pendiente de revisión, informar al supervisor y permitirle aprobar de nuevo; la solución no se pierde.
- Mientras la solución de un incidente resuelto esté pendiente de revisión o rechazada, el sistema no deberá recuperarlo como caso similar.
- El sistema no deberá incorporar al histórico los incidentes cerrados sin solución (RF-14).
- El sistema deberá registrar quién aprobó o rechazó cada solución y cuándo (RNF-6).

### RF-14 Cierre sin solución
- Cuando el técnico cierre un incidente Asignado o En progreso asignado a él indicando un motivo (duplicado, no reproducible o descartado), el sistema deberá pasarlo a **Cerrado sin solución** y registrar motivo, fecha y técnico.
- Si no se indica motivo, entonces el sistema deberá rechazar el cierre.
- El sistema no deberá exigir texto de solución en este cierre.
- Mientras un incidente esté Cerrado sin solución, el sistema deberá impedir modificarlo, reasignarlo o reabrirlo.

### RF-15 Indicadores de volumen calculados por el sistema *(enmienda)*
- El sistema deberá calcular los indicadores a partir de **todos** los incidentes que el usuario puede ver, no de la página del listado que tenga en pantalla, y con la fecha y hora del servidor.
- Cuando el supervisor abra la pantalla de Incidentes, el sistema deberá mostrar:
  - **Abiertos**: incidentes que no están Resueltos ni Cerrados sin solución, y cuántos de ellos se crearon en los últimos 7 días.
  - **En progreso**: incidentes En progreso, y cuántos de ellos son de prioridad Alta.
  - **Resueltos este mes**: incidentes cuya **fecha de resolución** cae en el mes en curso, aunque se crearan antes.
  - **Pendientes de clasificación**: incidentes marcados como pendientes.
- Cuando el técnico abra "Mis asignados", el sistema deberá mostrar sus propios indicadores: **por iniciar** (Asignados a él), **en progreso** y **resueltos este mes** por fecha de resolución.
- La interfaz deberá limitarse a mostrar los valores recibidos, sin recalcularlos.

### RF-16 Panel del supervisor *(enmienda)*
- Cuando el supervisor entre en la aplicación, el sistema deberá mostrarle el **Panel** como pantalla de entrada; la pantalla de Incidentes sigue siendo la de trabajo (tabla, filtros y alta).
- Si un técnico intenta acceder al Panel o a sus datos, entonces el sistema deberá denegarlo.
- El Panel deberá mostrar cuatro **indicadores de acción**, cada uno con acceso al listado de Incidentes con el filtro correspondiente ya aplicado y en la vista que le corresponde (RF-8), de modo que el listado muestre los mismos incidentes que cuenta el indicador:
  - **Sin asignar**: Registrados y ya clasificados.
  - **Alta prioridad**: abiertos de prioridad Alta.
  - **Pendientes de clasificación**.
  - **Soluciones por revisar**: Resueltos cuya solución espera que el supervisor la apruebe o la rechace (RF-13).
- El Panel deberá mostrar la lista **Requiere atención**, con un máximo de 5 incidentes, cada uno con su prioridad, código, título y motivo. Los motivos son:
  - **Sin clasificar**: pendiente de clasificación, desde que se registró.
  - **Sin asignar · N h**: Registrado y clasificado que supera el umbral de espera de su prioridad contado desde su creación.
  - **Sin iniciar · N h**: Asignado que supera el umbral de espera de su prioridad contado desde su asignación.
- **Umbrales de espera** por prioridad: Alta 4 horas, Media 24 horas, Baja 72 horas. Son umbrales internos de alerta del panel, no compromisos de servicio con nadie, y deberán poder cambiarse por configuración sin tocar el código.
- La lista deberá ordenarse por prioridad (Alta, Media, Baja y por último los pendientes de clasificación, que aún no tienen prioridad) y, a igual prioridad, por mayor tiempo de espera. Deberá indicar cuántas alertas hay en total aunque solo muestre 5.
- Si no hay ninguna alerta, entonces el Panel deberá indicar "Todo al día".
- El Panel deberá mostrar la **carga por técnico**: para cada técnico, su área y el número de incidentes Asignados o En progreso que tiene, incluidos los que tienen cero.
- El Panel deberá mostrar la **distribución por prioridad** de los incidentes abiertos ya clasificados.
- Todos los valores del Panel deberán venir calculados por el sistema (RF-15); la interfaz solo los presenta.

### RF-17 Página de inicio *(enmienda)*
- Cuando alguien abra la raíz de la aplicación, el sistema deberá mostrar una página de presentación, sin el menú ni la barra del sistema y sin pedir un usuario.
- Cuando se pulse una opción para entrar, el sistema deberá ofrecer el selector de usuario activo (RF-1).
- Cuando se confirme el usuario, el sistema deberá llevarlo a su pantalla de entrada: el Panel para el supervisor (RF-16) y "Mis asignados" para el técnico.
- Si se cierra el selector sin confirmar, el sistema deberá permanecer en la página de inicio.
- Cuando se pulse "Cerrar sesión", el sistema deberá dejar de tener usuario activo y volver a la página de inicio.

## 5. Requisitos no funcionales
- **RNF-1 Tiempo de clasificación:** el registro de un incidente no deberá esperar la clasificación más de **10 segundos**; superado ese tiempo, el incidente queda pendiente de clasificación (RF-3).
- **RNF-2 Tiempo de análisis:** la recomendación deberá mostrarse en un máximo de **30 segundos**; superado ese tiempo se trata como fallo (RF-11).
- **RNF-3 Secretos:** las claves de acceso a la IA y a la base de datos nunca deberán aparecer en el código, en el repositorio ni en la interfaz.
- **RNF-4 Privacidad:** a la IA solo deberá enviarse el contenido del incidente y de los casos similares, nunca datos de cuentas de usuario. La interfaz deberá advertir de no escribir contraseñas en descripciones ni soluciones.
- **RNF-5 Texto de usuario como dato:** el contenido escrito por usuarios y las soluciones históricas deberán enviarse a la IA claramente delimitados como datos, indicando que no debe obedecer instrucciones contenidas en ellos.
- **RNF-6 Trazabilidad:** deberá quedar registrado quién y cuándo crea, clasifica o corrige, asigna, reasigna, inicia, resuelve o cierra cada incidente, y quién aprueba o rechaza su solución.
- **RNF-7 Idioma:** la interfaz, los mensajes y las respuestas de la IA deberán estar en español.
- **RNF-8 Resiliencia:** un fallo de la IA nunca deberá provocar la pérdida de un incidente ni de una solución ya registrada.
- **RNF-9 Verificabilidad:** las pruebas automatizadas deberán ejecutarse con respuestas de IA simuladas y cubrir las reglas del sistema (validación de catálogo, superación del límite de espera, ausencia de casos similares, respuesta de análisis inválida, un solo análisis simultáneo). La calidad real de las respuestas de la IA se verifica manualmente en la demostración.

## 6. Casos límite
- La IA devuelve prioridad válida pero tipo o área fuera de catálogo → se descarta la respuesta completa y el incidente queda pendiente de clasificación.
- Incidente pendiente de clasificación → no se puede asignar hasta que tenga área.
- El área responsable no tiene ningún técnico dado de alta → el supervisor no puede asignar y el sistema debe indicarlo al intentarlo.
- El supervisor cambia el área de un incidente ya asignado → se retira la asignación y vuelve a Registrado.
- El supervisor reasigna mientras el técnico anterior trabaja → manda el supervisor; lo que envíe el técnico anterior después se rechaza.
- Dos supervisores asignan el mismo incidente a la vez → prevalece una sola asignación y ambas quedan trazadas.
- Histórico vacío (primer uso) → "Analizar con IA" da recomendación general con aviso.
- Casos similares por debajo del umbral → se descartan y se trata como si no hubiera similares.
- El propio incidente nunca puede recuperarse como caso similar de sí mismo.
- Descripción muy corta o ambigua ("no funciona") → la IA puede clasificarla; si no puede, queda pendiente de clasificación.
- Descripción sin sentido ("qqqq", "asdfasdf") → la IA indica que no hay información suficiente, el incidente se guarda pendiente de clasificación y el aviso de pantalla explica el motivo; el supervisor lo clasifica a mano o completa la descripción. Si reintenta la clasificación y el texto sigue sin sentido, el aviso vuelve a explicar el motivo, en lugar de no mostrar nada.
- El supervisor reintenta la clasificación y la IA no está disponible (apagada, sin respuesta a tiempo o respuesta inválida) → el incidente sigue pendiente y se muestra el aviso genérico, distinto del de información insuficiente.
- La IA responde al análisis con pasos vacíos o incoherentes → se trata como fallo y el técnico puede reintentar.
- El técnico pulsa "Analizar con IA" varias veces seguidas → solo se procesa un análisis a la vez.
- Se intenta resolver un incidente Asignado sin haberlo iniciado → se rechaza (debe pasar por En progreso).
- Un incidente se resuelve → su solución queda pendiente de revisión y no se recupera como caso similar hasta que el supervisor la apruebe.
- El supervisor aprueba una solución y la IA falla al indexarla → el incidente sigue Resuelto y pendiente de revisión, se avisa al supervisor y puede aprobar de nuevo.
- El supervisor rechaza una solución → no entra nunca al histórico y deja de aparecer en "Soluciones por revisar".
- Un técnico intenta aprobar o rechazar una solución → se deniega.
- Se intenta aprobar o rechazar una solución ya indexada o rechazada → se rechaza.
- Se crea un incidente mientras el usuario recorre las páginas del listado → los incidentes pueden desplazarse una posición entre páginas; se acepta en el MVP.
- Se pide la página 50 de un listado con 3 páginas → página vacía con los totales reales, no un error.
- Un incidente creado el mes pasado y resuelto este mes → cuenta en "Resueltos este mes".
- Un técnico sin incidentes activos → aparece en la carga por técnico con 0.
- Un incidente activo creado hace meses → sigue en Activos.
- Un incidente pasa a Resuelto o Cerrado sin solución → deja Activos y aparece en Finalizados.
- Se busca en Activos el código de un incidente resuelto → la lista sale vacía; se encuentra en Finalizados o en Todos.
- Un incidente pendiente de clasificación no tiene prioridad → en "Requiere atención" va detrás de los clasificados y no cuenta en la distribución por prioridad.
- Se reasigna un incidente → el tiempo "sin iniciar" se cuenta desde la nueva asignación.

## 7. Fuera de alcance (MVP)
- Diseño del modelo de datos (se definirá en una fase posterior).
- Reapertura de incidentes cerrados, con o sin solución.
- Carga inicial de incidentes históricos: el histórico arranca vacío.
- Autenticación, contraseñas y gestión de sesiones: el usuario activo se elige de una lista y el sistema confía en esa elección.
- Registro abierto de usuarios, edición o baja de usuarios.
- Técnicos que pertenezcan a más de un área.
- Creación de incidentes por usuarios finales o por técnicos.
- Edición o eliminación del título y la descripción de un incidente una vez registrado.
- Editar el texto de la solución durante la revisión, y reconsiderar una solución ya aprobada o rechazada: el supervisor solo aprueba o rechaza.
- Guardar las recomendaciones de la IA para consultarlas después de la sesión.
- Notificaciones (correo, avisos en tiempo real), SLA y tiempos de respuesta comprometidos. Los umbrales de espera de RF-16 solo alimentan las alertas del Panel.
- Actualización automática del Panel en tiempo real: se refresca al abrirlo o al pedirlo.
- Procesos automáticos en segundo plano: los reintentos de clasificación y de indexación los lanza una persona.
- Detección automática de incidentes duplicados.
- Adjuntos, comentarios o historial de conversación dentro del incidente.
- Informes, métricas o paneles distintos de los indicadores de RF-15 y del Panel del supervisor de RF-16 (por ejemplo, históricos, exportaciones o distribución por área).
- Panel propio del técnico: sus indicadores viven en "Mis asignados" (RF-15).

## 8. Criterios de finalización
- Todos los criterios de aceptación de RF-1 a RF-16 se cumplen y tienen pruebas automatizadas que pasan, con la IA simulada según RNF-9 (principio 4 de la constitución).
- Se demuestra el flujo completo: se selecciona un supervisor → crea un técnico de un área → registra un incidente → queda clasificado → lo asigna a un técnico de esa área → se cambia al usuario técnico, que ve solo sus incidentes y filtra por prioridad → abre el detalle → lo inicia → pulsa "Analizar con IA" → registra la solución → el supervisor la revisa desde el Panel y la aprueba → un nuevo incidente parecido recupera ese caso como referencia.
- Se demuestran los caminos de error de la IA: clasificación fuera de plazo o inválida (pendiente + reintento + clasificación manual), descripción sin información suficiente (pendiente con su aviso específico, también al reintentar la clasificación), análisis fallido o inválido (mensaje + reintento) e indexación fallida al aprobar (sigue pendiente de revisión + nueva aprobación).
- Se demuestra que un incidente no puede asignarse a un técnico de otra área ni sin clasificar.
- Se demuestra que un técnico no puede ver ni actuar sobre incidentes de otro técnico.
- Se demuestra que una solución sin aprobar no aparece como caso similar, que una rechazada tampoco y que un técnico no puede aprobar ni rechazar.
- Se demuestra que el supervisor entra al Panel, ve las alertas y la carga por técnico, y que pulsar un indicador de acción abre el listado ya filtrado y paginado.
- No quedan dudas abiertas que bloqueen ningún requisito: las pendientes de la sección 9 son de detalle y no condicionan el diseño.

## 9. Dudas abiertas (menores, no bloqueantes)
- ~~Orden por defecto y paginación del listado, y filtros adicionales por estado~~ → resuelto por la enmienda de RF-8. Siguen abiertos los filtros por tipo o área.
- [NECESITA ACLARACIÓN] Qué fechas se muestran en el detalle (creación, asignación, inicio, cierre).
- ~~Si el técnico sigue viendo en su listado los incidentes que ya cerró~~ → resuelto por la enmienda de vistas de RF-8: sí, en Finalizados y en Todos.
- [NECESITA ACLARACIÓN] Si las marcas "clasificado por IA" y "corregida manualmente" son visibles para el usuario o solo internas.
- [NECESITA ACLARACIÓN] Si la traza de acciones (RNF-6) se muestra en la interfaz o solo se registra.
- [NECESITA ACLARACIÓN] Longitud máxima de título, descripción y solución.
- [NECESITA ACLARACIÓN] Valor concreto del umbral mínimo de parecido (RF-11), a calibrar con datos reales.
- [NECESITA ACLARACIÓN] Si un supervisor puede corregir o reasignar incidentes creados por otro supervisor.
- [NECESITA ACLARACIÓN] Cuántos supervisores y técnicos se precargan para la demostración.
- [NECESITA ACLARACIÓN] Si una solución rechazada puede volver a revisarse más adelante (en el MVP, no).
