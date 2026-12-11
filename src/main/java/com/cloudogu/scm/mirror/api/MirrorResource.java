/*
 * Copyright (c) 2020 - present Cloudogu GmbH
 *
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, version 3.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see https://www.gnu.org/licenses/.
 */

package com.cloudogu.scm.mirror.api;

import com.cloudogu.scm.mirror.LocalFilterConfiguration;
import com.cloudogu.scm.mirror.LogEntry;
import com.cloudogu.scm.mirror.LogStore;
import com.cloudogu.scm.mirror.MirrorAccessConfiguration;
import com.cloudogu.scm.mirror.MirrorConfiguration;
import com.cloudogu.scm.mirror.MirrorConfigurationStore;
import com.cloudogu.scm.mirror.MirrorService;
import com.cloudogu.scm.mirror.MirrorProgress;
import com.cloudogu.scm.mirror.NotConfiguredForMirrorException;
import de.otto.edison.hal.Embedded;
import de.otto.edison.hal.HalRepresentation;
import de.otto.edison.hal.Links;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.QueryParam;
import sonia.scm.NotFoundException;
import sonia.scm.api.v2.resources.ErrorDto;
import sonia.scm.repository.NamespaceAndName;
import sonia.scm.repository.Repository;
import sonia.scm.repository.RepositoryManager;
import sonia.scm.web.VndMediaType;
import sonia.scm.web.api.DtoValidator;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.util.List;
import java.util.stream.Collectors;

import static org.mapstruct.factory.Mappers.getMapper;

@OpenAPIDefinition(tags = {
  @Tag(name = "Repository Mirror")
})
public class MirrorResource {

  private final MirrorConfigurationStore configurationService;
  private final MirrorService mirrorService;
  private final RepositoryManager repositoryManager;
  private final LogStore logStore;

  private final MirrorAccessConfigurationDtoToConfigurationMapper fromAccessConfigurationDtoMapper = getMapper(MirrorAccessConfigurationDtoToConfigurationMapper.class);
  private final MirrorAccessConfigurationToConfigurationDtoMapper toAccessConfigurationDtoMapper;
  private final MirrorFilterConfigurationDtoToDaoMapper fromFiltersDtoMapper = getMapper(MirrorFilterConfigurationDtoToDaoMapper.class);
  private final MirrorFilterConfigurationToDtoMapper toFiltersDtoMapper;

  private final LogEntryMapper logEntryMapper = getMapper(LogEntryMapper.class);
  private final MirrorProgressMapper mirrorProgressMapper = getMapper(MirrorProgressMapper.class);

  @Inject
  public MirrorResource(MirrorConfigurationStore configurationService,
                        MirrorService mirrorService,
                        RepositoryManager repositoryManager,
                        MirrorAccessConfigurationToConfigurationDtoMapper toAccessConfigurationDtoMapper,
                        LogStore logStore, MirrorFilterConfigurationToDtoMapper toFiltersDtoMapper) {
    this.configurationService = configurationService;
    this.mirrorService = mirrorService;
    this.repositoryManager = repositoryManager;
    this.logStore = logStore;
    this.toAccessConfigurationDtoMapper = toAccessConfigurationDtoMapper;
    this.toFiltersDtoMapper = toFiltersDtoMapper;
  }

  @GET
  @Path("/accessConfiguration")
  @Produces("application/json")
  @Operation(
    summary = "Read current mirror access configuration of a Repository",
    tags = "Repository Mirror",
    operationId = "read_repository_mirror_access_config"
  )
  @ApiResponse(
    responseCode = "200",
    description = "Repository mirror access config read successfully",
    content = @Content(
      mediaType = "application/json",
      schema = @Schema(implementation = MirrorAccessConfigurationDto.class)
    )
  )
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to read the mirror configuration"
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public Response getAccessConfiguration(@PathParam("namespace") String namespace, @PathParam("name") String name) {
    Repository repository = loadRepository(namespace, name);
    MirrorConfiguration configuration =
      configurationService.getConfiguration(repository)
      .orElseThrow(() -> new NotConfiguredForMirrorException(repository));
    return Response
      .status(200)
      .entity(toAccessConfigurationDtoMapper.map(configuration, repository))
      .build();
  }

  @PUT
  @Path("/accessConfiguration")
  @Consumes("application/json")
  @Operation(
    summary = "Update current mirror access configuration of a Repository",
    description = """
      This endpoint allows to update the current mirror access configuration of a Repository Mirror.
      Important Notes:
      
      ## Changing URL of Source Repository
      
      You can change the URL of the source repository that is mirrored by this Repository Mirror.
      But be aware that if the differences between the previous and the new source repository are not fast-forwardable,
      the history will be forcefully overwritten.
      If the new source repository lacks certain refs like branches or tags, then those refs will be removed from the
      Repository Mirror.
      Therefore, this might result in data missing from the Repository Mirror.
      So be careful when changing the URL.
      
      ## Synchronization Period
      
      The synchronization period determines the time interval, in which the repository mirror will be resynced.
      The value of synchronization period will be interpreted as minutes between each resync.
      Set this value to 0, if you want to disable the automatic resync.
      """,
    tags = "Repository Mirror",
    operationId = "update_repository_mirror_access_config",
    requestBody = @RequestBody(
      content = @Content(
        mediaType = "application/json",
        schema = @Schema(implementation = MirrorAccessConfigurationDto.class)
      )
    )
  )
  @ApiResponse(responseCode = "204", description = "Repository mirror access config updated successfully")
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to update the mirror configuration"
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public void setAccessConfiguration(@PathParam("namespace") String namespace, @PathParam("name") String name, @Valid MirrorAccessConfigurationDto configurationDto) {
    SynchronizationPeriodValidator.check(configurationDto.getSynchronizationPeriod());
    if (configurationDto.getProxyConfiguration().isOverwriteGlobalConfiguration()) {
      DtoValidator.validate(configurationDto.getProxyConfiguration());
    }
    MirrorAccessConfiguration configuration = fromAccessConfigurationDtoMapper.map(configurationDto);
    Repository repository = loadRepository(namespace, name);
    configurationService.setAccessConfiguration(repository, configuration);
  }

  @PATCH
  @Path("/accessConfiguration")
  @Consumes("application/json")
  @Operation(
    summary = "Partially updates the current mirror access configuration of a Repository",
    description = """
      This endpoint allows you to partially update the mirror access configuration of a repository.
      This endpoint does not require for every field to be sent for a valid request.
      Only send the fields that should be updated.
      Every omitted field remains untouched.
      
      To omit a field, do not set its value to `null`, but instead remove it completely from the request body.
      Because the value `null` will be used as the value that should be set.
      For example this request body, will set the Username and Password Credentials object to null,
      while every other field remains untouched:
      
      {
        "usernamePasswordCredential": null
      }
      
      And this request body, will only update the password:
      
      {
        "usernamePasswordCredential": {
          "password": "veryStrongPassword!"
        }
      }
      """,
    tags = "Repository Mirror",
    operationId = "patch_repository_mirror_access_config",
    requestBody = @RequestBody(
      content = @Content(
        mediaType = "application/json",
        schema = @Schema(implementation = MirrorAccessConfigurationPatchDto.class)
      )
    )
  )
  @ApiResponse(responseCode = "204", description = "Repository mirror access config patched successfully")
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to update the mirror configuration"
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public void patchAccessConfiguration(@PathParam("namespace") String namespace,
                                       @PathParam("name") String name,
                                       @NotNull MirrorAccessConfigurationPatchDto patch) {
    patch.consumeSynchronizationPeriod(SynchronizationPeriodValidator::check);
    Repository repository = loadRepository(namespace, name);
    configurationService.updateAccessConfiguration(
      repository, current -> fromAccessConfigurationDtoMapper.merge(current, patch)
    );
  }

  @GET
  @Path("/filterConfiguration")
  @Produces("application/json")
  @Operation(
    summary = "Read current mirror filter configuration of a Repository",
    tags = "Repository Mirror",
    operationId = "read_repository_mirror_filter_config"
  )
  @ApiResponse(
    responseCode = "200",
    description = "Repository mirror filter config read successfully",
    content = @Content(
      mediaType = "application/json",
      schema = @Schema(implementation = LocalMirrorFilterConfigurationDto.class)
    )
  )
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to read the mirror configuration"
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public Response getFilterConfiguration(@PathParam("namespace") String namespace, @PathParam("name") String name) {
    Repository repository = loadRepository(namespace, name);
    MirrorConfiguration configuration =
      configurationService.getConfiguration(repository)
        .orElseThrow(() -> new NotConfiguredForMirrorException(repository));
    return Response
      .status(200)
      .entity(toFiltersDtoMapper.map(configuration, repository))
      .build();
  }

  @PUT
  @Path("/filterConfiguration")
  @Consumes("application/json")
  @Operation(
    summary = "Update current mirror filter configuration of a Repository",
    description = """
      This endpoint allows to update the current mirror filter configuration of a Repository Mirror.
     
      ## Branch and Tag Filter
      
      This filter allows you to define a list of branches and tags that will be synced.
      The branches and tags can be defined with the use of wildcards.
      For example, this filter ["main", "develop", "feature/*", "*v"] would only sync branches and tags
      with the names main, develop, a name that starts with the prefix "feature/" or a name that ends on "v".
     
      ## Commit Requirements
      
      It also allows you to define some requirements for commits to be accepted by the repository mirror.
      You can require commits to be signed and also more specifically signed by an expected list of allowed gpg keys.
      You can also reject commits that are not fast-forwardable.
     
      ## Commit Content Filter
      
      Additionally, you can also filter out the synchronization of lfs files.
      """,
    tags = "Repository Mirror",
    operationId = "update_repository_mirror_filter_config",
    requestBody = @RequestBody(
      content = @Content(
        mediaType = "application/json",
        schema = @Schema(implementation = LocalMirrorFilterConfigurationDto.class)
      )
    )
  )
  @ApiResponse(responseCode = "204", description = "Repository mirror filter config updated successfully")
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to update the mirror configuration"
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public void setFilterConfiguration(@PathParam("namespace") String namespace, @PathParam("name") String name, @Valid LocalMirrorFilterConfigurationDto filtersDto) {
    LocalFilterConfiguration configuration = fromFiltersDtoMapper.map(filtersDto);
    Repository repository = loadRepository(namespace, name);
    configurationService.setFilterConfiguration(repository, configuration);
  }

  @POST
  @Path("/sync")
  @Operation(
    summary = "Start a synchronization of a Repository Mirror manually.",
    description = """
      This endpoint allows you to trigger the synchronization of a repository mirror manually.
      By providing the query parameter "reloadLfs" with the value "true", you can also forcefully reload every lfs file.
      The usage of this endpoint does not disable the automatic synchronization.
      """,
    tags = "Repository Mirror",
    operationId = "start_repository_mirror_synchronization"
  )
  @ApiResponse(responseCode = "204", description = "Manual synchronization started successfully")
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to start mirror synchronization"
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public void syncMirror(@PathParam("namespace") String namespace, @PathParam("name") String name, @QueryParam("reloadLfs") boolean reloadLfs) {
    mirrorService.updateMirror(loadRepository(namespace, name), reloadLfs);
  }

  @GET
  @Path("/progress")
  @Produces("application/json")
  @Operation(
    summary = "Reads the progress of the current synchronization",
    tags = "Repository Mirror",
    operationId = "read_repository_mirror_synchronization_progress"
  )
  @ApiResponse(
    responseCode = "200",
    description = "Synchronization Progress read successfully",
    content = @Content(
      mediaType = "application/json",
      schema = @Schema(implementation = MirrorProgressDto.class)
    )
  )
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to read the mirror synchronization progress"
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public MirrorProgressDto getProgress(@Context UriInfo uriInfo, @PathParam("namespace") String namespace, @PathParam("name") String name) {
    MirrorProgress progress = mirrorService.getProgress(loadRepository(namespace, name));
    return mirrorProgressMapper.map(progress, uriInfo);
  }

  @POST
  @Path("/unmirror")
  @Operation(
    summary = "Marks a Repository Mirror as a usual Repository",
    description = """
      This marks a repository mirror as a usual repository, by deleting its mirror access and filter config.
      No synchronization will happen afterwards and the repository will also no longer be marked as a mirror.
      If you might require the current mirror config later, you should back it up before unmirroring.
      """,
    tags = "Repository Mirror",
    operationId = "unmirror_repository_mirror"
  )
  @ApiResponse(responseCode = "204", description = "Unmirrored repository successfully")
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(
    responseCode = "403",
    description = "not authorized, the current user does not have the permission to unmirror this repository."
  )
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public void unmirror(@PathParam("namespace") String namespace, @PathParam("name") String name) {
    mirrorService.unmirror(loadRepository(namespace, name));
  }

  @GET
  @Path("/logs")
  @Produces("application/json")
  @Operation(
    summary = "Reads the logs of every synchronization of a Repository Mirror",
    tags = "Repository Mirror",
    operationId = "read_repository_mirror_synchronization_logs"
  )
  @ApiResponse(
    responseCode = "200",
    description = "Synchronization logs read successfully",
    content = @Content(
      mediaType = "application/json",
      schema = @Schema(implementation = HalRepresentation.class)
    )
  )
  @ApiResponse(responseCode = "401", description = "not authenticated / invalid credentials")
  @ApiResponse(responseCode = "403", description = "not authorized, the current user does not have the ")
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public HalRepresentation getLogs(@Context UriInfo uriInfo, @PathParam("namespace") String namespace, @PathParam("name") String name) {
    Repository repository = loadRepository(namespace, name);
    List<LogEntry> entries = logStore.get(repository);
    List<LogEntryDto> dtos = entries.stream().map(logEntryMapper::map).collect(Collectors.toList());

    Links links = Links.linkingTo().self(uriInfo.getAbsolutePath().toASCIIString()).build();
    Embedded embedded = Embedded.embedded("entries", dtos);

    return new HalRepresentation(links, embedded);
  }

  private Repository loadRepository(String namespace, String name) {
    NamespaceAndName namespaceAndName = new NamespaceAndName(namespace, name);
    Repository repository = repositoryManager.get(namespaceAndName);
    if (repository == null) {
      throw new NotFoundException(Repository.class, namespaceAndName.toString());
    }
    return repository;
  }

}
