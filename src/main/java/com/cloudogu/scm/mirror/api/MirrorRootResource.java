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

import com.cloudogu.scm.mirror.GlobalMirrorConfiguration;
import com.cloudogu.scm.mirror.MirrorConfiguration;
import com.cloudogu.scm.mirror.MirrorConfigurationStore;
import com.cloudogu.scm.mirror.MirrorPermissions;
import com.cloudogu.scm.mirror.MirrorService;
import com.google.common.base.Strings;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.mapstruct.factory.Mappers;
import sonia.scm.api.v2.resources.ErrorDto;
import sonia.scm.api.v2.resources.RepositoryLinkProvider;
import sonia.scm.repository.Repository;

import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Response;
import sonia.scm.web.VndMediaType;

import java.net.URI;

import static org.mapstruct.factory.Mappers.getMapper;
import static sonia.scm.ScmConstraintViolationException.Builder.doThrow;

@OpenAPIDefinition(tags = {
  @Tag(name = "Repository Mirror")
})
@Path("v2/mirror/")
public class MirrorRootResource {

  private final Provider<MirrorResource> mirrorResource;
  private final RepositoryLinkProvider repositoryLinkProvider;
  private final MirrorService mirrorService;
  private final MirrorConfigurationStore configurationService;
  private final GlobalMirrorConfigurationDtoToGlobalConfigurationMapper fromDtoMapper = getMapper(GlobalMirrorConfigurationDtoToGlobalConfigurationMapper.class);
  private final GlobalMirrorConfigurationToGlobalConfigurationDtoMapper toDtoMapper;
  private final MirrorCreationDtoMapper mirrorCreationDtoMapper = Mappers.getMapper(MirrorCreationDtoMapper.class);

  @Inject
  public MirrorRootResource(Provider<MirrorResource> mirrorResource, RepositoryLinkProvider repositoryLinkProvider, MirrorService mirrorService, MirrorConfigurationStore configurationService, GlobalMirrorConfigurationToGlobalConfigurationDtoMapper toDtoMapper) {
    this.mirrorResource = mirrorResource;
    this.repositoryLinkProvider = repositoryLinkProvider;
    this.mirrorService = mirrorService;
    this.configurationService = configurationService;
    this.toDtoMapper = toDtoMapper;
  }

  @POST
  @Path("/repositories")
  @Consumes("application/json")
  @Operation(
    summary = "Creates a repository as a mirror of another repository of the same type.",
    description = """
      Creates a new repository as a mirror of another repository.
      Currently only Git and SVN repositories support mirroring.
      The mirrored source repository needs to be of the same type as this repository (either Git or SVN).
      As soon as the repository has been created, the user will receive a 201 response.
      The initial mirror sync will probably still be going on,
      therefore the repository will be empty without any refs at the beginning.
      """,
    tags = "Repository Mirror",
    operationId = "create_mirror"
  )
  @ApiResponse(responseCode = "201", description = "Repository created successfully")
  @ApiResponse(responseCode = "401", description = "Not authenticated / Invalid credentials")
  @ApiResponse(responseCode = "403", description = "Not authorized, the current user does not have the permission to create repositories.")
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public Response createMirrorRepository(@Valid MirrorCreationDto requestDto) {
    SynchronizationPeriodValidator.check(requestDto.getSynchronizationPeriod());
    doThrow().violation("certificate must not be empty")
      .when(
        requestDto.getCertificateCredential() != null && Strings.isNullOrEmpty(requestDto.getCertificateCredential().getCertificate())
      );

    Repository repository = mirrorCreationDtoMapper.mapToRepository(requestDto);
    MirrorConfiguration configuration = mirrorCreationDtoMapper.mapToConfiguration(requestDto);
    Repository mirror = mirrorService.createMirror(configuration, repository);
    return Response.created(URI.create(repositoryLinkProvider.get(mirror.getNamespaceAndName()))).build();
  }

  @Path("/repositories/{namespace}/{name}")
  public MirrorResource repository(@PathParam("namespace") String namespace, @PathParam("name") String name) {
    return mirrorResource.get();
  }

  @GET
  @Path("/configuration")
  @Produces("application/json")
  @Operation(
    summary = "Read current global mirror configuration",
    tags = "Repository Mirror",
    operationId = "read_global_mirror_config"
  )
  @ApiResponse(
    responseCode = "200",
    description = "Global mirror config read successfully",
    content = @Content(
      mediaType = "application/json",
      schema = @Schema(implementation = GlobalMirrorConfigurationDto.class)
    )
  )
  @ApiResponse(responseCode = "401", description = "Not authenticated / Invalid credentials")
  @ApiResponse(responseCode = "403", description = "Not authorized, the current user does not have the permission to read the global config")
  @ApiResponse(
    responseCode = "500",
    description = "internal server error",
    content = @Content(
      mediaType = VndMediaType.ERROR_TYPE,
      schema = @Schema(implementation = ErrorDto.class)
    )
  )
  public GlobalMirrorConfigurationDto getGlobalMirrorConfiguration() {
    MirrorPermissions.checkGlobalMirrorReadPermission();
    GlobalMirrorConfiguration configuration =
      configurationService.getGlobalConfiguration();
    return toDtoMapper.map(configuration);
  }

  @PUT
  @Path("/configuration")
  @Consumes("application/json")
  @Operation(
    summary = "Update global mirror configuration",
    tags = "Repository Mirror",
    operationId = "set_global_mirror_config",
    requestBody = @RequestBody(
      content = @Content(
        mediaType = "application/json",
        schema = @Schema(implementation = GlobalMirrorConfigurationDto.class)
      )
    )
  )
  @ApiResponse(responseCode = "204", description = "Global mirror config updated successfully")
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
  public void setGlobalMirrorConfiguration(@Valid GlobalMirrorConfigurationDto configurationDto) {
    MirrorPermissions.checkGlobalMirrorWritePermission();
    GlobalMirrorConfiguration configuration = fromDtoMapper.map(configurationDto);
    configurationService.setGlobalConfiguration(configuration);
  }
}
